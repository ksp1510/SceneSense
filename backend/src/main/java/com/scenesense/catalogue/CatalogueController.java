package com.scenesense.catalogue;

import com.scenesense.catalogue.CatalogueDtos.CameraDetailDto;
import com.scenesense.catalogue.CatalogueDtos.CameraSummaryDto;
import com.scenesense.catalogue.CatalogueDtos.LensDetailDto;
import com.scenesense.catalogue.CatalogueDtos.LensSummaryDto;
import com.scenesense.catalogue.CatalogueDtos.ManufacturerDto;
import com.scenesense.common.error.ApiException;
import com.scenesense.common.error.ErrorCode;
import com.scenesense.photography.catalogue.CameraEntry;
import com.scenesense.photography.catalogue.CameraType;
import com.scenesense.photography.catalogue.Catalogue;
import com.scenesense.photography.catalogue.LensEntry;
import com.scenesense.photography.catalogue.Manufacturer;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * The camera and lens catalogue, read-only (PHASE-4-PLAN §6.2). Only verified entries are offered,
 * unless unverified ones are switched on for local review (D4).
 */
@RestController
@RequestMapping("/api/v1")
public class CatalogueController {

  static final int MAX_QUERY_LENGTH = 80;

  private final Catalogue catalogue;
  private final boolean showUnverified;

  public CatalogueController(Catalogue catalogue, CatalogueProperties properties) {
    this.catalogue = catalogue;
    this.showUnverified = properties.showUnverified();
  }

  @GetMapping("/manufacturers")
  public List<ManufacturerDto> manufacturers() {
    return Stream.of(Manufacturer.values()).map(ManufacturerDto::from).toList();
  }

  @GetMapping("/cameras")
  public List<CameraSummaryDto> cameras(
      @RequestParam(required = false) Manufacturer manufacturer,
      @RequestParam(required = false) CameraType type,
      @RequestParam(required = false) String q) {
    String query = query(q);
    return catalogue.cameras(showUnverified).stream()
        .filter(c -> manufacturer == null || c.manufacturer() == manufacturer)
        .filter(c -> type == null || c.type() == type)
        .filter(c -> matches(c.manufacturer(), c.model(), query))
        .map(CameraSummaryDto::from)
        .toList();
  }

  @GetMapping("/cameras/{id}")
  public CameraDetailDto camera(@PathVariable String id) {
    return CameraDetailDto.from(
        catalogue.camera(id, showUnverified).orElseThrow(() -> notFound("Camera")));
  }

  /** Lenses, or with {@code cameraId} only those the body takes (with whether it crops). */
  @GetMapping("/lenses")
  public List<LensSummaryDto> lenses(
      @RequestParam(required = false) String cameraId, @RequestParam(required = false) String q) {
    String query = query(q);
    if (cameraId == null || cameraId.isBlank()) {
      return catalogue.lenses(showUnverified).stream()
          .filter(l -> matches(l.manufacturer(), l.model(), query))
          .map(l -> LensSummaryDto.from(l, null))
          .toList();
    }
    CameraEntry camera =
        catalogue
            .camera(cameraId.strip(), showUnverified)
            .orElseThrow(() -> ApiException.validation("cameraId", "Unknown camera."));
    return catalogue.compatibleLenses(camera, showUnverified).stream()
        .filter(l -> matches(l.manufacturer(), l.model(), query))
        .flatMap(l -> catalogue.pairing(camera, l, showUnverified).stream())
        .map(LensSummaryDto::from)
        .toList();
  }

  @GetMapping("/lenses/{id}")
  public LensDetailDto lens(@PathVariable String id) {
    LensEntry lens = catalogue.lens(id, showUnverified).orElseThrow(() -> notFound("Lens"));
    return LensDetailDto.from(lens);
  }

  private static String query(String q) {
    if (q == null || q.isBlank()) {
      return null;
    }
    if (q.length() > MAX_QUERY_LENGTH) {
      throw ApiException.validation("q", "Search text must be at most 80 characters.");
    }
    return q.strip().toLowerCase(Locale.ROOT);
  }

  /** Every word of the query appears in the manufacturer and model. */
  private static boolean matches(Manufacturer manufacturer, String model, String query) {
    if (query == null) {
      return true;
    }
    String text = (manufacturer.displayName() + " " + model).toLowerCase(Locale.ROOT);
    return Stream.of(query.split("\\s+")).allMatch(text::contains);
  }

  private static ApiException notFound(String what) {
    return new ApiException(ErrorCode.RESOURCE_NOT_FOUND, what + " not found.");
  }
}
