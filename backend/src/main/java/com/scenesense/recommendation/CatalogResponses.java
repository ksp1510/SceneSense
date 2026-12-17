package com.scenesense.recommendation;

import com.scenesense.photography.equipment.CameraSpec;
import com.scenesense.photography.equipment.GenericProfile;
import com.scenesense.photography.equipment.LensSpec;
import com.scenesense.photography.equipment.Stabilisation;
import com.scenesense.photography.intent.IntentProfile;
import java.util.List;

/** Read-only catalogue data for the web app's pickers. */
final class CatalogResponses {

  private CatalogResponses() {}

  record IntentDto(String id, String name, String description, boolean isDefault) {
    static IntentDto from(IntentProfile p) {
      return new IntentDto(p.intentId().name(), p.name(), p.description(), p.isDefault());
    }
  }

  /** A generic profile with the values a user can start from when entering their own gear. */
  record GenericProfileDto(
      String id, String name, String description, CameraDto camera, LensDto lens) {
    static GenericProfileDto from(GenericProfile p) {
      return new GenericProfileDto(
          p.id(), p.name(), p.description(), CameraDto.from(p.camera()), LensDto.from(p.lens()));
    }
  }

  record StabilisationDto(String presence, Double ratedStops) {
    static StabilisationDto from(Stabilisation s) {
      return new StabilisationDto(s.presence().name(), s.ratedStops());
    }
  }

  record CameraDto(
      String name,
      String sensorFormat,
      double cropFactor,
      double isoMinimum,
      double isoMaximum,
      double slowestShutterSeconds,
      double fastestShutterSeconds,
      StabilisationDto stabilisation,
      List<String> focusAreas,
      List<String> meteringModes,
      boolean supportsBracketing) {
    static CameraDto from(CameraSpec c) {
      return new CameraDto(
          c.name(),
          c.sensorFormat().name(),
          c.effectiveCropFactor(),
          c.isoMinimum(),
          c.isoMaximum(),
          c.slowestShutterSeconds(),
          c.fastestShutterSeconds(),
          StabilisationDto.from(c.bodyStabilisation()),
          c.focusAreas().stream().map(Enum::name).toList(),
          c.meteringModes().stream().map(Enum::name).toList(),
          c.supportsBracketing());
    }
  }

  record LensDto(
      String name,
      double focalLengthMinimumMm,
      double focalLengthMaximumMm,
      double maximumApertureWide,
      double maximumApertureTele,
      double minimumAperture,
      StabilisationDto stabilisation) {
    static LensDto from(LensSpec l) {
      return new LensDto(
          l.name(),
          l.focalLengthMinimumMm(),
          l.focalLengthMaximumMm(),
          l.maximumApertureWide(),
          l.maximumApertureTele(),
          l.minimumAperture(),
          StabilisationDto.from(l.stabilisation()));
    }
  }
}
