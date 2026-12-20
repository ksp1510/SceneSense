package com.scenesense.knowledge;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Searches passages held in memory (PHASE-6-PLAN K7): cosine similarity over embeddings and BM25
 * over words, each ranked, then fused by reciprocal rank. Hundreds of passages make this fast
 * enough; Atlas takes over when the corpus outgrows it.
 */
public final class InMemoryKnowledgeRetriever implements KnowledgeRetriever {

  /** Reciprocal rank fusion constant, as commonly used. */
  private static final int RRF_K = 60;

  /** Candidates taken from each ranking before fusion. */
  private static final int CANDIDATES = 50;

  private static final double BM25_K1 = 1.2;
  private static final double BM25_B = 0.75;
  private static final Set<String> STOPWORDS =
      Set.of(
          "a", "an", "and", "are", "as", "at", "be", "by", "can", "do", "does", "for", "from",
          "how", "i", "in", "is", "it", "my", "of", "on", "or", "should", "so", "that", "the",
          "this", "to", "use", "what", "when", "which", "why", "with", "you", "your");

  private record Entry(
      KnowledgeChunk chunk, double[] unit, Map<String, Integer> terms, int length) {}

  private record Index(
      List<Entry> entries, Map<String, Integer> documentFrequency, double avgLength) {}

  private final double minSimilarity;
  private volatile Index index = new Index(List.of(), Map.of(), 0);

  public InMemoryKnowledgeRetriever(double minSimilarity) {
    this.minSimilarity = minSimilarity;
  }

  @Override
  public void load(List<KnowledgeChunk> chunks) {
    List<Entry> entries = new ArrayList<>();
    Map<String, Integer> df = new HashMap<>();
    long total = 0;
    for (KnowledgeChunk chunk : chunks) {
      // The heading counts twice: it says what the passage is about.
      List<String> tokens = tokens(chunk.heading() + " " + chunk.heading() + " " + chunk.text());
      Map<String, Integer> terms = new HashMap<>();
      tokens.forEach(t -> terms.merge(t, 1, Integer::sum));
      terms.keySet().forEach(t -> df.merge(t, 1, Integer::sum));
      total += tokens.size();
      entries.add(new Entry(chunk, unit(chunk.embedding()), terms, tokens.size()));
    }
    index =
        new Index(
            List.copyOf(entries),
            Map.copyOf(df),
            entries.isEmpty() ? 0 : (double) total / entries.size());
  }

  @Override
  public boolean hasEmbeddings() {
    return index.entries().stream().anyMatch(e -> e.unit() != null);
  }

  @Override
  public List<Hit> search(Query query) {
    Index current = index;
    List<Entry> eligible =
        current.entries().stream()
            .filter(e -> query.includeDrafts() || e.chunk().status() == Guide.Status.REVIEWED)
            .filter(e -> query.topic() == null || e.chunk().tags().topics().contains(query.topic()))
            .toList();

    Map<Entry, Double> fused = new LinkedHashMap<>();
    Map<Entry, Set<Match>> matched = new HashMap<>();

    double[] q = unit(query.vector());
    if (q != null) {
      List<Map.Entry<Entry, Double>> semantic = new ArrayList<>();
      for (Entry e : eligible) {
        if (e.unit() != null && e.unit().length == q.length) {
          double similarity = dot(q, e.unit());
          if (similarity >= minSimilarity) {
            semantic.add(Map.entry(e, similarity));
          }
        }
      }
      fuse(semantic, Match.SEMANTIC, fused, matched);
    }

    List<String> queryTerms = tokens(query.text()).stream().distinct().toList();
    List<Map.Entry<Entry, Double>> keyword = new ArrayList<>();
    int n = current.entries().size();
    for (Entry e : eligible) {
      double score = 0;
      for (String term : queryTerms) {
        Integer tf = e.terms().get(term);
        if (tf == null) {
          continue;
        }
        int docs = current.documentFrequency().getOrDefault(term, 0);
        double idf = Math.log(1 + (n - docs + 0.5) / (docs + 0.5));
        double norm = 1 - BM25_B + BM25_B * e.length() / Math.max(1, current.avgLength());
        score += idf * tf * (BM25_K1 + 1) / (tf + BM25_K1 * norm);
      }
      if (score > 0) {
        keyword.add(Map.entry(e, score));
      }
    }
    fuse(keyword, Match.KEYWORD, fused, matched);

    return fused.entrySet().stream()
        .sorted(
            Map.Entry.<Entry, Double>comparingByValue()
                .reversed()
                .thenComparing(m -> m.getKey().chunk().id()))
        .limit(query.limit())
        .map(m -> new Hit(m.getKey().chunk(), m.getValue(), Set.copyOf(matched.get(m.getKey()))))
        .toList();
  }

  private static void fuse(
      List<Map.Entry<Entry, Double>> ranking,
      Match match,
      Map<Entry, Double> fused,
      Map<Entry, Set<Match>> matched) {
    ranking.sort(
        Map.Entry.<Entry, Double>comparingByValue()
            .reversed()
            .thenComparing(m -> m.getKey().chunk().id()));
    for (int rank = 0; rank < Math.min(CANDIDATES, ranking.size()); rank++) {
      Entry e = ranking.get(rank).getKey();
      fused.merge(e, 1.0 / (RRF_K + rank + 1), Double::sum);
      matched.computeIfAbsent(e, k -> EnumSet.noneOf(Match.class)).add(match);
    }
  }

  /** Lower-case words without accents, stopwords or plural endings. */
  static List<String> tokens(String text) {
    String folded =
        Normalizer.normalize(text, Normalizer.Form.NFD)
            .replaceAll("\\p{M}", "")
            .toLowerCase(Locale.ROOT);
    List<String> tokens = new ArrayList<>();
    for (String word : folded.split("[^\\p{L}\\p{N}]+")) {
      if (word.isEmpty() || STOPWORDS.contains(word)) {
        continue;
      }
      if (word.length() == 1 && !Character.isDigit(word.charAt(0))) {
        continue;
      }
      tokens.add(stem(word));
    }
    return tokens;
  }

  private static String stem(String word) {
    if (word.length() > 4 && word.endsWith("ies")) {
      return word.substring(0, word.length() - 3) + "y";
    }
    if (word.length() > 3 && word.endsWith("s") && !word.endsWith("ss")) {
      return word.substring(0, word.length() - 1);
    }
    return word;
  }

  private static double[] unit(double[] vector) {
    if (vector == null || vector.length == 0) {
      return null;
    }
    double norm = Math.sqrt(dot(vector, vector));
    if (norm == 0) {
      return null;
    }
    double[] unit = new double[vector.length];
    for (int i = 0; i < vector.length; i++) {
      unit[i] = vector[i] / norm;
    }
    return unit;
  }

  private static double dot(double[] a, double[] b) {
    double sum = 0;
    for (int i = 0; i < a.length; i++) {
      sum += a[i] * b[i];
    }
    return sum;
  }
}
