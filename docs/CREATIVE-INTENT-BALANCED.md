# **SceneSense – Creative Intent: Balanced**

Default recommendation profile

> Source: the project's "Design Guide" document. Despite that name, it specifies the
> Balanced creative intent; it is not a general UI design guide.

## **1. Definition**

**Balanced** is SceneSense's default photography recommendation mode. Its objective is to produce a technically sound, natural-looking photograph without excessively prioritising one photographic characteristic.

The engine should balance five priorities:

1. Subject sharpness.
2. Appropriate depth of field.
3. Controlled image noise.
4. Highlight and shadow preservation.
5. Natural colour and exposure.

Unlike creative modes such as Bokeh, Freeze Motion or Long Exposure, Balanced should not deliberately sacrifice one aspect of image quality to maximise another.

**Core principle:** Recommend the most practical settings that produce a sharp, well-exposed and visually pleasing photograph, given the scene and equipment.

## **2. Recommendation-engine behaviour**

### **2.1 Processing pipeline**

**Scene Analysis**

Subject · Lighting · Movement · Environment

**Equipment Evaluation**

Camera · Sensor · Lens · Aperture · Stabilisation

**Balanced Priority Engine**

Sharpness · Depth · Noise · Exposure · Colour

**Settings Calculation and Validation**

Exposure combinations · Compatibility · Trade-offs

**Balanced Recommendations**

Primary settings · Alternatives · Explanations

### **2.2 Priority weights**

Use these initial weights as a ranking heuristic, not as universal scientific constants.

| Priority                            | Weight |
| ----------------------------------- | ------ |
| Subject sharpness                   | 30%    |
| Exposure and highlight preservation | 25%    |
| Depth of field                      | 20%    |
| Noise control                       | 15%    |
| Natural colour                      | 10%    |

The weights should be dynamically adjusted according to the scene.

For example:

- A moving animal increases the importance of shutter speed and autofocus.
- A landscape increases the importance of depth of field.
- A low-light portrait increases the importance of subject sharpness over minimum ISO.
- A high-contrast landscape increases the importance of highlight preservation.

### **2.3 Exposure recommendation logic**

The engine should follow this decision sequence:

**Step 1 – Identify the subject**

Determine whether the primary subject is:

- Stationary.
- Moving slowly.
- Moving quickly.
- A group of subjects.
- A complex scene with multiple focal points.

**Step 2 – Determine depth-of-field requirements**

Examples:

| Scene          | Aperture strategy                                       |
| -------------- | ------------------------------------------------------- |
| Landscape      | Moderate aperture, typically f/8                        |
| Portrait       | Moderately wide aperture, depending on subject and lens |
| Group portrait | Narrower aperture to accommodate multiple faces         |
| Architecture   | Moderate aperture                                       |
| Wildlife       | Wide aperture when shutter speed is important           |
| Street         | Moderate aperture for flexibility                       |

These are starting strategies, not fixed presets.

**Step 3 – Determine minimum practical shutter speed**

Consider:

- Subject movement.
- Focal length.
- Camera handling.
- Stabilisation.
- Intended output resolution.

**Step 4 – Determine ISO**

Start with a low ISO where possible, but increase it when necessary to maintain the required shutter speed.

**Step 5 – Evaluate exposure**

Use actual exposure measurements where available. Otherwise, provide a camera-meter-based adjustment instruction rather than inventing an exact shutter speed.

**Step 6 – Validate settings**

Ensure all settings are compatible with the selected camera and lens.

## **3. Scene-specific Balanced behaviour**

The Balanced profile should adapt automatically without asking users to select a photography genre manually.

| Detected scene | Balanced behaviour                                                    |
| -------------- | --------------------------------------------------------------------- |
| Landscape      | Prioritise depth of field and highlight preservation.                 |
| Portrait       | Prioritise eye sharpness and natural background separation.           |
| Street         | Balance subject sharpness with environmental context.                 |
| Wildlife       | Increase shutter speed to avoid subject blur.                         |
| Architecture   | Prioritise overall sharpness and straight perspective.                |
| Indoor         | Balance available light, shutter speed and ISO.                       |
| Night          | Prioritise usable exposure while recommending support when necessary. |
| Macro          | Consider shallow depth of field and focus stacking.                   |
| Moving subject | Prioritise an appropriate shutter speed.                              |

## **4. UI design – Balanced profile**

The Balanced option should be the default selected intent.

### **A. Creative intent selector**

**Choose photographic intent**

Default

**Balanced**

A well-rounded photograph with good sharpness, exposure, detail and natural colours.

Sharpness

Natural exposure

Detail

Other intents remain available, but Balanced is automatically selected for new analyses.

### **B. Results screen**

**SCENESENSE**

Balanced

[Five green highlights of the latest federal budget | Canadian Geographic](https://images.openai.com/static-rsc-4/m62fWNxZUQqtEj54xOjz-tVmwMM92b9JQN2A55y2HJNNt3Dj4dzoiEp_Qjyes7iiE269zewHTGhP6FKfu35fmblTLRKDeYpIbN0rZ783o23jo0cZkDszSNIBw0FatE8frFl9jahfd0Lp9xcJzQeVBiqscedjDhpjEeVryDTFYWo?purpose=inline)

[canadiangeographic.ca](https://canadiangeographic.ca/article/five-green-highlights-latest-federal-budget?utm_source=chatgpt.com)

# **Mountain landscape**

Detected scene · Outdoor · Stationary subject

**Recommended camera settings**

APERTURE

# **f/8**

SHUTTER

# **Meter-based**

ISO

# **100–400**

MODE

# **A / Av**

**Why these settings?**

A moderate aperture provides useful landscape depth of field. Low ISO helps preserve image quality. Shutter speed should be checked against the camera's meter and handheld stability.

**Apply settings to your camera**

Illustrative UI. Actual recommendations depend on measured or camera-metered exposure and equipment specifications.

### **C. Settings explanation interaction**

Each setting should be expandable.

For example:

**Aperture – f/8**

Recommended starting point

Balanced

Provides useful depth of field for the landscape while generally avoiding the diffraction penalties of very small apertures.

**Shutter speed – Meter-based**

Set a shutter speed that produces the correct exposure. Use a tripod if the resulting speed is too slow for handheld shooting.

**ISO – 100–400**

Prefer the lower end when light permits. Increase ISO if needed to prevent unwanted motion blur.

## **5. Technical implementation**

### **5.1 Intent configuration**

Store the Balanced profile as a versioned configuration rather than hardcoding its behaviour in the frontend.

```json
{
  "intentId": "BALANCED",
  "name": "Balanced",
  "isDefault": true,
  "version": 1,
  "priorities": {
    "subjectSharpness": 0.30,
    "exposurePreservation": 0.25,
    "depthOfField": 0.20,
    "noiseControl": 0.15,
    "naturalColor": 0.10
  },
  "adaptiveRules": {
    "movingSubject": {
      "increaseShutterPriority": true
    },
    "landscape": {
      "increaseDepthOfFieldPriority": true
    },
    "lowLight": {
      "allowHigherIsoForSharpness": true
    },
    "highDynamicRange": {
      "prioritizeHighlightProtection": true
    }
  },
  "output": {
    "primaryRecommendation": true,
    "alternativeRecommendations": true,
    "explainSettings": true,
    "showAssumptions": true
  }
}
```

### **5.2 Recommendation output schema**

```json
{
  "intent": "BALANCED",
  "scene": "LANDSCAPE",
  "recommendation": {
    "shootingMode": "APERTURE_PRIORITY",
    "aperture": {
      "value": 8,
      "unit": "F_STOP"
    },
    "shutterSpeed": {
      "value": null,
      "status": "REQUIRES_METERING"
    },
    "iso": {
      "minimum": 100,
      "maximum": 400,
      "preferred": 100
    },
    "focusMode": "SINGLE_AF",
    "meteringMode": "MULTI",
    "whiteBalance": "DAYLIGHT"
  },
  "priorities": [
    "SUBJECT_SHARPNESS",
    "EXPOSURE_PRESERVATION",
    "DEPTH_OF_FIELD"
  ],
  "explanations": [],
  "assumptions": [],
  "warnings": [],
  "confidence": 0.82
}
```

The schema should distinguish a fixed value, a recommended range and a value requiring camera metering. The UI must never display a missing value as though it were a confirmed setting.

### **5.3 Engine pseudocode**

```java
public Recommendation generateBalancedRecommendation(
        SceneAnalysis scene,
        CameraProfile camera,
        LensProfile lens) {

    ScenePriorities priorities =
        priorityResolver.resolveBalanced(scene);

    ApertureRecommendation aperture =
        apertureEngine.recommend(scene, lens, priorities);

    ShutterRecommendation shutter =
        shutterEngine.recommend(scene, camera, lens);

    IsoRecommendation iso =
        isoEngine.recommend(scene, camera, shutter);

    FocusRecommendation focus =
        focusEngine.recommend(scene);

    ExposureRecommendation exposure =
        exposureEngine.calculate(
            scene,
            aperture,
            shutter,
            iso
        );

    Recommendation result = new Recommendation(
        aperture,
        shutter,
        iso,
        focus,
        exposure,
        priorities
    );

    compatibilityValidator.validate(
        result,
        camera,
        lens
    );

    return result;
}
```

This is an architectural skeleton; the individual engines need explicit algorithms, uncertainty handling and tested camera constraints.

## **6. Alternative recommendations**

Balanced should offer alternatives without changing the selected creative intent.

For example, for a landscape:

| Alternative          | Adjustment          | Trade-off                                    |
| -------------------- | ------------------- | -------------------------------------------- |
| More detail in depth | Narrower aperture   | May require slower shutter or higher ISO     |
| Cleaner image        | Lower ISO           | May require tripod or slower shutter         |
| Handheld stability   | Faster shutter      | May require higher ISO                       |
| More dynamic range   | Exposure bracketing | Requires multiple frames and post-processing |

The user should be able to compare these against the primary recommendation.

## **7. Acceptance criteria**

The Balanced profile is ready when:

- It is selected by default for a new analysis.
- It identifies the scene without requiring manual genre selection.
- It adapts recommendations to subject movement.
- It adapts depth-of-field recommendations to the scene.
- It considers camera and lens limitations.
- It calculates or explicitly defers uncertain exposure values to camera metering.
- It explains each recommended setting.
- It offers alternative configurations.
- It does not sacrifice subject sharpness merely to minimise ISO.
- It clearly communicates assumptions and uncertainty.

## **8. Important engineering decision**

Balanced must not mean using f/8, ISO 100 and 1/125 s for every photograph.

It means finding the best practical compromise for the particular scene.

A portrait, a bird in flight and a mountain landscape require very different exposure decisions even when all three use the Balanced intent.

**Recommended implementation:** Make Balanced the baseline recommendation engine, then implement Bokeh, Freeze Motion, Maximum Sharpness, Motion Blur and Low Light as variations of the same engine with different priority weights and constraints. This avoids building six independent recommendation systems.
