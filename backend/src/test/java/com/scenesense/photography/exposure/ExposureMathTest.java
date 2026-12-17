package com.scenesense.photography.exposure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

class ExposureMathTest {

  @Test
  void ev100AnchorsMatchTheDefinition() {
    assertThat(ExposureMath.ev100(1, 1, 100)).isCloseTo(0, within(1e-9));
    assertThat(ExposureMath.ev100(8, 1 / 125.0, 100)).isCloseTo(12.966, within(0.001));
    assertThat(ExposureMath.ev100(16, 1 / 100.0, 100)).isCloseTo(14.644, within(0.001));
  }

  @Test
  void eachFactorChangesExposureByOneStop() {
    double base = ExposureMath.ev100(5.6, 1 / 60.0, 200);
    assertThat(ExposureMath.ev100(5.6, 1 / 60.0, 400)).isCloseTo(base - 1, within(1e-9));
    assertThat(ExposureMath.ev100(5.6, 1 / 120.0, 200)).isCloseTo(base + 1, within(1e-9));
    assertThat(ExposureMath.ev100(5.6 * Math.sqrt(2), 1 / 60.0, 200))
        .isCloseTo(base + 1, within(1e-9));
  }

  @Test
  void rejectsNonPositiveValues() {
    assertThatThrownBy(() -> ExposureMath.ev100(0, 1, 100))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> ExposureMath.ev100(8, -1, 100))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> ExposureMath.ev100(8, 1, Double.NaN))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void thirdStopExposureValueAgreesWithExactValueForNominalSettings() {
    Stop f8 = Stop.nearestAperture(8);
    Stop s125 = Stop.nearestShutter(1 / 125.0);
    Stop iso100 = Stop.nearestIso(100);
    assertThat(ExposureMath.ev100Thirds(f8, s125, iso100)).isEqualTo(39); // 13 stops
    assertThat(ExposureMath.ev100Thirds(f8, s125, iso100) / 3.0)
        .isCloseTo(ExposureMath.ev100(f8.exact(), s125.exact(), iso100.exact()), within(1e-9));
  }

  @Test
  void thirdStopExposureValueRejectsMixedKinds() {
    assertThatThrownBy(() -> ExposureMath.ev100Thirds(Stop.iso(0), Stop.shutter(0), Stop.iso(0)))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @ParameterizedTest
  @CsvSource({
    "1.0,0", "1.4,3", "2,6", "2.8,9", "4,12", "5.6,15", "8,18", "11,21", "16,24", "22,27", "3.5,11",
    "6.3,16", "7.1,17"
  })
  void apertureIndicesFollowTheThirdStopScale(double fNumber, int index) {
    Stop stop = Stop.nearestAperture(fNumber);
    assertThat(stop.index()).isEqualTo(index);
    assertThat(Double.parseDouble(stop.label())).isEqualTo(fNumber);
  }

  @ParameterizedTest
  @CsvSource({
    "1,0,1\"",
    "0.5,3,0.5\"",
    "0.0333333,15,1/30",
    "0.008,21,1/125",
    "0.004,24,1/250",
    "0.001,30,1/1000",
    "0.00025,36,1/4000",
    "30,-15,30\""
  })
  void shutterIndicesFollowTheThirdStopScale(double seconds, int index, String label) {
    Stop stop = Stop.nearestShutter(seconds);
    assertThat(stop.index()).isEqualTo(index);
    assertThat(stop.label()).isEqualTo(label);
  }

  @ParameterizedTest
  @CsvSource({"100,0", "200,3", "400,6", "800,9", "3200,15", "12800,21", "64,-2", "125,1"})
  void isoIndicesFollowTheThirdStopScale(double iso, int index) {
    Stop stop = Stop.nearestIso(iso);
    assertThat(stop.index()).isEqualTo(index);
    assertThat(Double.parseDouble(stop.label())).isEqualTo(iso);
  }

  /** Catches a misaligned label table: every label must be within 12% of its exact value. */
  @ParameterizedTest
  @EnumSource(Stop.Kind.class)
  void everyLabelIsCloseToItsExactValue(Stop.Kind kind) {
    int index = -20;
    while (!isValid(kind, index)) {
      index++;
    }
    int checked = 0;
    for (; isValid(kind, index); index++) {
      Stop stop = new Stop(kind, index);
      double labelled = parse(stop.label());
      assertThat(labelled / stop.exact()).as(stop.display()).isBetween(0.88, 1.12);
      checked++;
    }
    assertThat(checked).isGreaterThan(30);
  }

  @Test
  void roundingHelpersRespectTheirDirection() {
    // 1/400 is faster than 1/320; "at least as fast as 1/300" is 1/320.
    assertThat(Stop.shutterAtLeastAsFastAs(1 / 300.0).label()).isEqualTo("1/320");
    assertThat(Stop.shutterAtLeastAsFastAs(1 / 125.0).label()).isEqualTo("1/125");
    assertThat(Stop.apertureNoNarrowerThan(10.67).label()).isEqualTo("10");
    assertThat(Stop.apertureNoWiderThan(10.67).label()).isEqualTo("11");
    assertThat(Stop.apertureNoNarrowerThan(16).label()).isEqualTo("16");
  }

  @Test
  void displayAddsUnits() {
    assertThat(Stop.nearestAperture(5.6).display()).isEqualTo("f/5.6");
    assertThat(Stop.nearestShutter(1 / 125.0).display()).isEqualTo("1/125 s");
    assertThat(Stop.nearestShutter(2).display()).isEqualTo("2 s");
    assertThat(Stop.nearestIso(400).display()).isEqualTo("ISO 400");
  }

  @Test
  void stopsOutsideTheScaleAreRejectedOrClamped() {
    assertThatThrownBy(() -> Stop.aperture(100)).isInstanceOf(IllegalArgumentException.class);
    assertThat(Stop.aperture(0).plus(-100).label()).isEqualTo("0.8");
    assertThat(Stop.aperture(0).canMove(-100)).isFalse();
  }

  private static boolean isValid(Stop.Kind kind, int index) {
    try {
      new Stop(kind, index);
      return true;
    } catch (IllegalArgumentException e) {
      return false;
    }
  }

  private static double parse(String label) {
    if (label.endsWith("\"")) {
      return Double.parseDouble(label.substring(0, label.length() - 1));
    }
    if (label.startsWith("1/")) {
      return 1 / Double.parseDouble(label.substring(2));
    }
    return Double.parseDouble(label);
  }
}
