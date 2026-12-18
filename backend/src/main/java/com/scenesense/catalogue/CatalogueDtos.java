package com.scenesense.catalogue;

import com.scenesense.photography.catalogue.CameraEntry;
import com.scenesense.photography.catalogue.Catalogue;
import com.scenesense.photography.catalogue.LensEntry;
import com.scenesense.photography.catalogue.Manufacturer;
import com.scenesense.photography.catalogue.SourceRef;
import com.scenesense.photography.catalogue.Verification;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * Catalogue responses. Every value keeps the key of the source it came from, so the web app can
 * link to the manufacturer's page. Who verified an entry is not exposed.
 */
final class CatalogueDtos {

  private CatalogueDtos() {}

  record ManufacturerDto(String id, String name) {
    static ManufacturerDto from(Manufacturer m) {
      return new ManufacturerDto(m.name(), m.displayName());
    }
  }

  record VerificationDto(String status, LocalDate verifiedOn, boolean retired) {
    static VerificationDto from(Verification v) {
      return new VerificationDto(v.status().name(), v.verifiedOn(), v.retired());
    }
  }

  record SourceDto(
      String key,
      String url,
      String title,
      String documentVersion,
      String region,
      LocalDate retrievedOn) {
    static List<SourceDto> from(Map<String, SourceRef> sources) {
      return sources.entrySet().stream()
          .sorted(Map.Entry.comparingByKey())
          .map(e ->
              new SourceDto(
                  e.getKey(),
                  e.getValue().url(),
                  e.getValue().title(),
                  e.getValue().documentVersion(),
                  e.getValue().region(),
                  e.getValue().retrievedOn()))
          .toList();
    }
  }

  record CameraSummaryDto(
      String id,
      String manufacturer,
      String manufacturerName,
      String model,
      String type,
      String sensorFormat,
      String lensMount,
      String builtInLensId,
      VerificationDto verification) {
    static CameraSummaryDto from(CameraEntry c) {
      return new CameraSummaryDto(
          c.id(),
          c.manufacturer().name(),
          c.manufacturer().displayName(),
          c.model(),
          c.type().name(),
          c.sensor().format().name(),
          c.mount().lensMount(),
          c.mount().builtInLensId(),
          VerificationDto.from(c.verification()));
    }
  }

  /** A body with every value as stated (null when not stated) and the source it came from. */
  record CameraDetailDto(
      String id,
      String manufacturer,
      String manufacturerName,
      String model,
      String type,
      CameraEntry.Sensor sensor,
      CameraEntry.Mount mount,
      CameraEntry.Iso iso,
      CameraEntry.Shutter shutter,
      Group<String> exposureModes,
      AutofocusDto autofocus,
      Group<String> metering,
      CameraEntry.StabilisationGroup stabilisation,
      ImageFormatsDto imageFormats,
      List<SourceDto> sources,
      VerificationDto verification) {
    static CameraDetailDto from(CameraEntry c) {
      var af = c.autofocus();
      var formats = c.imageFormats();
      return new CameraDetailDto(
          c.id(),
          c.manufacturer().name(),
          c.manufacturer().displayName(),
          c.model(),
          c.type().name(),
          c.sensor(),
          c.mount(),
          c.iso(),
          c.shutter(),
          Group.of(c.exposureModes().values(), c.exposureModes().source()),
          af == null
              ? null
              : new AutofocusDto(names(af.focusModes()), names(af.focusAreas()), af.source()),
          c.metering() == null ? null : Group.of(c.metering().values(), c.metering().source()),
          c.stabilisation(),
          formats == null
              ? null
              : new ImageFormatsDto(
                  names(formats.values()), formats.bracketing(), formats.source()),
          SourceDto.from(c.sources()),
          VerificationDto.from(c.verification()));
    }
  }

  record Group<T>(List<T> values, String source) {
    static Group<String> of(Collection<? extends Enum<?>> values, String source) {
      return new Group<>(names(values), source);
    }
  }

  record AutofocusDto(List<String> focusModes, List<String> focusAreas, String source) {}

  record ImageFormatsDto(List<String> values, Boolean bracketing, String source) {}

  /**
   * @param cropMode only when listed for a body: true when the body crops the frame for this lens
   */
  record LensSummaryDto(
      String id,
      String manufacturer,
      String manufacturerName,
      String model,
      String lensMount,
      String coverage,
      double focalLengthMinimumMm,
      double focalLengthMaximumMm,
      double maximumApertureWide,
      double maximumApertureTele,
      Boolean cropMode,
      VerificationDto verification) {
    static LensSummaryDto from(LensEntry l, Boolean cropMode) {
      var o = l.optics();
      return new LensSummaryDto(
          l.id(),
          l.manufacturer().name(),
          l.manufacturer().displayName(),
          l.model(),
          l.lensMount(),
          l.coverage().name(),
          o.focalLengthMinimumMm(),
          o.focalLengthMaximumMm(),
          o.maximumApertureWide(),
          o.maximumApertureTele(),
          cropMode,
          VerificationDto.from(l.verification()));
    }

    static LensSummaryDto from(Catalogue.Pairing pairing) {
      return from(pairing.lens(), pairing.cropMode());
    }
  }

  record LensDetailDto(
      String id,
      String manufacturer,
      String manufacturerName,
      String model,
      String lensMount,
      String coverage,
      LensEntry.Optics optics,
      LensEntry.MinimumAperture minimumAperture,
      CameraEntry.StabilisationGroup stabilisation,
      List<SourceDto> sources,
      VerificationDto verification) {
    static LensDetailDto from(LensEntry l) {
      return new LensDetailDto(
          l.id(),
          l.manufacturer().name(),
          l.manufacturer().displayName(),
          l.model(),
          l.lensMount(),
          l.coverage().name(),
          l.optics(),
          l.minimumAperture(),
          l.stabilisation(),
          SourceDto.from(l.sources()),
          VerificationDto.from(l.verification()));
    }
  }

  private static List<String> names(Collection<? extends Enum<?>> values) {
    return values == null ? null : values.stream().map(Enum::name).sorted().toList();
  }
}
