package com.scenesense.knowledge;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.scenesense.security.RateLimitPolicy;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

class KnowledgeIndexTest {

  private final KnowledgeIngestor ingestor = mock(KnowledgeIngestor.class);
  private final KnowledgeChunkRepository repository = mock(KnowledgeChunkRepository.class);
  private final KnowledgeRetriever retriever = mock(KnowledgeRetriever.class);

  private KnowledgeIndex index(boolean ingest) {
    var properties =
        new KnowledgeProperties(
            "knowledge/index.v1.json",
            ingest,
            true,
            KnowledgeProperties.Retriever.MEMORY,
            200,
            10,
            1600,
            0.25,
            new RateLimitPolicy(120, Duration.ofHours(1)),
            300,
            5,
            new RateLimitPolicy(20, Duration.ofHours(1)));
    return new KnowledgeIndex(properties, ingestor, repository, retriever);
  }

  @Test
  void startsWithoutTheDatabaseAndTriesAgainBeforeASearch() {
    when(ingestor.ingest())
        .thenThrow(new IllegalStateException("MongoDB unreachable"))
        .thenReturn(new KnowledgeIngestor.Report(1, 0, 0, 0, false));
    when(repository.findAll()).thenReturn(List.of());
    KnowledgeIndex index = index(true);

    assertThatCode(index::prepareQuietly).doesNotThrowAnyException();
    index.ensureReady();
    index.ensureReady();

    verify(ingestor, times(2)).ingest();
    verify(retriever, times(1)).load(List.of());
  }

  @Test
  void aSearchFailsWhileTheDatabaseIsStillDown() {
    when(repository.findAll()).thenThrow(new IllegalStateException("MongoDB unreachable"));
    assertThatThrownBy(index(false)::ensureReady).hasMessageContaining("unreachable");
  }
}
