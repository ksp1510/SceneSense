package com.scenesense.equipment;

import com.scenesense.common.error.ApiException;
import com.scenesense.common.error.ErrorCode;
import com.scenesense.equipment.UserEquipment.CameraPart;
import com.scenesense.equipment.UserEquipment.LensPart;
import com.scenesense.photography.equipment.EquipmentProfile;
import com.scenesense.security.RateLimiter;
import com.scenesense.users.UserService;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

/**
 * The user's saved kits (PHASE-4-PLAN §6, §14). Every lookup includes the user, so another user's
 * kit is "not found". At most one kit is the default: the service clears the others first, and a
 * partial unique index backs it up.
 */
@Service
public class EquipmentService {

  private final UserEquipmentRepository kits;
  private final MongoTemplate mongo;
  private final EquipmentResolver resolver;
  private final EquipmentProperties properties;
  private final RateLimiter rateLimiter;
  private final UserService users;
  private final Clock clock;

  public EquipmentService(
      UserEquipmentRepository kits,
      MongoTemplate mongo,
      EquipmentResolver resolver,
      EquipmentProperties properties,
      RateLimiter rateLimiter,
      UserService users,
      Clock clock) {
    this.kits = kits;
    this.mongo = mongo;
    this.resolver = resolver;
    this.properties = properties;
    this.rateLimiter = rateLimiter;
    this.users = users;
    this.clock = clock;
  }

  public List<UserEquipment> list(String userId) {
    return kits.findByUserIdOrderByCreatedAtAsc(userId);
  }

  public UserEquipment get(String userId, String id) {
    return kits.findByIdAndUserId(id, userId).orElseThrow(EquipmentService::notFound);
  }

  public UserEquipment create(String userId, EquipmentRequest request) {
    writeAllowed(userId);
    long existing = kits.countByUserId(userId);
    if (existing >= properties.maxKitsPerUser()) {
      throw new ApiException(
          ErrorCode.CONFLICT,
          "You can save up to %d kits. Delete one to add another."
              .formatted(properties.maxKitsPerUser()));
    }
    Kit kit = validate(userId, request, null);
    // The first kit is always the default.
    boolean makeDefault = existing == 0 || Boolean.TRUE.equals(request.isDefault());
    if (makeDefault) {
      clearDefault(userId, null);
    }
    Instant now = clock.instant();
    return save(
        new UserEquipment(
            null,
            userId,
            kit.nickname(),
            kit.nicknameKey(),
            kit.camera(),
            kit.lenses(),
            makeDefault,
            resolver.catalogueVersion(),
            now,
            now));
  }

  public UserEquipment replace(String userId, String id, EquipmentRequest request) {
    writeAllowed(userId);
    UserEquipment current = get(userId, id);
    Kit kit = validate(userId, request, id);
    boolean makeDefault = request.isDefault() == null ? current.defaultKit() : request.isDefault();
    if (makeDefault && !current.defaultKit()) {
      clearDefault(userId, id);
    }
    return save(
        new UserEquipment(
            current.id(),
            userId,
            kit.nickname(),
            kit.nicknameKey(),
            kit.camera(),
            kit.lenses(),
            makeDefault,
            resolver.catalogueVersion(),
            current.createdAt(),
            clock.instant()));
  }

  /** Permanent (S10). Deleting the default leaves none; the user picks another. */
  public void delete(String userId, String id) {
    writeAllowed(userId);
    if (kits.deleteByIdAndUserId(id, userId) == 0) {
      throw notFound();
    }
  }

  public UserEquipment makeDefault(String userId, String id) {
    writeAllowed(userId);
    UserEquipment current = get(userId, id);
    if (current.defaultKit()) {
      return current;
    }
    clearDefault(userId, id);
    return save(
        new UserEquipment(
            current.id(),
            userId,
            current.nickname(),
            current.nicknameKey(),
            current.camera(),
            current.lenses(),
            true,
            current.catalogueVersionAtSave(),
            current.createdAt(),
            clock.instant()));
  }

  /** One of the user's kits with one of its lenses, for a recommendation (S7). */
  /**
   * @param cameraCatalogueId the kit camera's catalogue id; null for a camera the user described
   */
  public record ResolvedKit(EquipmentProfile profile, String cameraCatalogueId) {}

  public ResolvedKit resolve(String userId, String id, Integer lensIndex) {
    UserEquipment kit = get(userId, id);
    int index = lensIndex == null ? 0 : lensIndex;
    if (index < 0 || index >= kit.lenses().size()) {
      throw ApiException.validation(
          "equipment.lensIndex", "This kit has no lens at that position.");
    }
    EquipmentProfile profile =
        resolver.kit(
            kit.camera(),
            kit.lenses().get(index),
            "equipment.savedEquipmentId",
            "equipment.lensIndex");
    return new ResolvedKit(profile, kit.camera().catalogueId());
  }

  // --- Validation --------------------------------------------------------------------------

  private record Kit(
      String nickname, String nicknameKey, CameraPart camera, List<LensPart> lenses) {}

  /** Normalises the request and checks every lens against the camera (S1, S3, S4). */
  private Kit validate(String userId, EquipmentRequest request, String selfId) {
    String nickname = request.nickname().strip();
    String key = nickname.toLowerCase(Locale.ROOT);
    kits.findByUserIdAndNicknameKey(userId, key)
        .filter(other -> !other.id().equals(selfId))
        .ifPresent(other -> {
          throw new ApiException(
              ErrorCode.CONFLICT, "You already have equipment called \"" + nickname + "\".");
        });
    if (request.lenses().size() > properties.maxLensesPerKit()) {
      throw ApiException.validation(
          "lenses", "A kit can hold up to %d lenses.".formatted(properties.maxLensesPerKit()));
    }
    CameraPart camera = normalise(request.camera());
    List<LensPart> lenses = new ArrayList<>();
    Set<String> catalogueLenses = new HashSet<>();
    for (int i = 0; i < request.lenses().size(); i++) {
      LensPart lens = normalise(request.lenses().get(i));
      String field = "lenses[" + i + "]";
      if (lens.fromCatalogue() && !catalogueLenses.add(lens.catalogueId())) {
        throw ApiException.validation(field, "This lens is already in the kit.");
      }
      resolver.kit(camera, lens, "camera", field);
      lenses.add(lens);
    }
    return new Kit(nickname, key, camera, List.copyOf(lenses));
  }

  private static CameraPart normalise(CameraPart part) {
    return part.fromCatalogue()
        ? new CameraPart(part.catalogueId().strip(), null)
        : new CameraPart(null, part.userEntered());
  }

  private static LensPart normalise(LensPart part) {
    return part.fromCatalogue()
        ? new LensPart(part.catalogueId().strip(), null)
        : new LensPart(null, part.userEntered());
  }

  // --- Storage -----------------------------------------------------------------------------

  private void clearDefault(String userId, String exceptId) {
    Criteria criteria = Criteria.where("userId").is(userId).and("defaultKit").is(true);
    if (exceptId != null) {
      criteria = criteria.and("_id").ne(exceptId);
    }
    mongo.updateMulti(
        new Query(criteria), new Update().set("defaultKit", false), UserEquipment.class);
  }

  private UserEquipment save(UserEquipment kit) {
    try {
      return kits.save(kit);
    } catch (DuplicateKeyException e) {
      // Another request changed the user's kits at the same moment.
      throw new ApiException(
          ErrorCode.CONFLICT, "Your equipment changed at the same time. Try again.");
    }
  }

  private void writeAllowed(String userId) {
    users.requireActive(userId);
    RateLimiter.Decision decision =
        rateLimiter.tryAcquire(properties.writesPerUser(), "equipment:user:" + userId);
    if (!decision.allowed()) {
      throw new ApiException(
          ErrorCode.RATE_LIMITED,
          "You've made too many equipment changes. Try again later.",
          List.of(),
          decision.retryAfterSeconds());
    }
  }

  private static ApiException notFound() {
    return new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Saved equipment not found.");
  }
}
