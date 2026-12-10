# Product Requirements Document (PRD)
## AI Photography Assistant – SceneSense

**Document version:** 1.0  
**Date:** December 2026  
**Product type:** Responsive, AI-powered web application  
**Primary platform:** Mobile-first Progressive Web Application (PWA)  
**Working product name:** SceneSense

---

## 1. Product Overview

### 1.1 Vision

SceneSense is an AI-powered photography assistant that helps users take better photographs by analysing the scene visible through their smartphone camera and recommending appropriate camera settings.

The application acts as a knowledgeable photography instructor who understands the scene, available lighting, subject movement, composition and the user's camera equipment.

Instead of searching online for the correct settings for every photographic situation, users can point their phone towards a scene and receive contextual recommendations.

### 1.2 Problem Statement

Photography beginners and intermediate photographers often struggle with:

- Selecting the correct aperture, shutter speed and ISO.
- Understanding how lighting conditions affect exposure.
- Choosing appropriate focus modes and autofocus areas.
- Photographing different subjects, including landscapes, wildlife, portraits and moving objects.
- Understanding how their camera's capabilities affect recommended settings.
- Knowing when to use a tripod, ND filter or external flash.
- Translating photography theory into practical camera settings.

Existing photography guides generally provide generic recommendations rather than analysing the actual scene.

SceneSense aims to bridge this gap through visual AI analysis and photography knowledge retrieval.

### 1.3 Product Objectives

1. Analyse a real-world scene using a smartphone camera.
2. Identify the primary photographic subject and scene type.
3. Estimate lighting and movement conditions.
4. Recommend technically appropriate camera settings.
5. Adapt recommendations to the user's actual camera and lens.
6. Explain why each setting is recommended.
7. Offer alternative settings for different creative results.
8. Educate users while helping them take better photographs.

### 1.4 Product Philosophy

The application should not simply return numbers such as ISO 400, f/5.6 and 1/250 s.

It should explain:

- What settings to use.
- Why those settings are suitable.
- What will happen if the user changes them.
- What compromises are involved.
- How to achieve a different photographic effect.

The objective is to make users better photographers, not merely provide presets.

---

## 2. Target Audience

### Primary users

**Photography beginners**
- Own a DSLR, mirrorless camera or advanced smartphone.
- Understand basic camera operation but struggle with manual settings.
- Need simple, actionable guidance.

**Intermediate photographers**
- Understand exposure fundamentals.
- Want recommendations adapted to changing lighting and subject conditions.
- Want to experiment with creative photography.

**Travel and outdoor photographers**
- Photograph landscapes, mountains, architecture, wildlife and night scenes.
- Need quick recommendations in changing outdoor conditions.

### Secondary users

**Advanced and professional photographers**
- Want a second opinion on exposure and shooting techniques.
- Need alternative creative settings.
- Want assistance planning complex lighting and photographic situations.

---

## 3. Core User Experience

### 3.1 Main User Journey

1. User opens SceneSense.
2. User selects their camera and lens profile, or chooses a generic camera profile.
3. User opens Scene Analyzer.
4. Application requests camera permission.
5. Smartphone's rear camera displays a live preview.
6. User points the phone towards the intended photographic subject.
7. User captures a frame for analysis.
8. AI analyses the image and contextual information.
9. Photography recommendation engine evaluates the scene against photography rules and camera capabilities.
10. Application displays recommended settings.
11. User can change the desired photographic result.
12. Application recalculates the recommendations.
13. User follows the instructions on their actual camera.
14. User can capture a test photograph and request further advice.

### 3.2 Main Application Screens

#### A. Dashboard

Contains:
- Start Scene Analysis.
- My Camera Equipment.
- Photography Learning Centre.
- Saved Recommendations.
- Recent Analyses.
- Settings and Preferences.

#### B. Scene Analyzer

Contains:
- Live camera preview.
- Front/rear camera switching where supported.
- Capture button.
- Camera permission status.
- Subject/scene guidance overlay.
- Flashlight control where supported.
- Analysis button.
- Optional manual scene description.

The application should capture a still frame for analysis rather than continuously transmitting video to the AI service.

#### C. Scene Analysis Results

Display:

**Detected Scene**
- Scene category.
- Primary subject.
- Lighting conditions.
- Subject movement.
- Approximate shooting environment.
- Analysis confidence and uncertainties.

**Recommended Camera Settings**

- Shooting mode: Manual / Aperture Priority / Shutter Priority.
- Aperture.
- Shutter speed.
- ISO.
- White balance.
- Autofocus mode.
- Focus area.
- Metering mode.
- Drive mode.
- Exposure compensation.
- Lens/focal length recommendation, where relevant.
- Tripod, filter or flash recommendation.

**Why These Settings?**

Provide a concise explanation for every major recommendation.

**Alternative Results**

- Best overall image.
- Maximum background blur.
- Maximum sharpness/depth of field.
- Freeze movement.
- Motion blur / creative exposure.
- Low-noise image.

#### D. Camera Equipment

Users can manage their photography equipment.

Camera profile:
- Brand.
- Model.
- Camera type.
- Sensor format.
- Available ISO range.
- Supported shutter speeds.
- Supported exposure modes.
- Autofocus capabilities.
- Stabilisation capabilities.
- Supported file formats.

Lens profile:
- Lens brand.
- Model.
- Focal length or zoom range.
- Maximum aperture.
- Minimum aperture.
- Optical stabilisation.
- Compatible camera mount.

Users must be able to add multiple camera and lens combinations.

#### E. Learning Centre

Educational content organized into:

- Exposure triangle.
- Aperture.
- Shutter speed.
- ISO.
- Focus and autofocus.
- Metering.
- White balance.
- Composition.
- Lighting.
- Landscape photography.
- Portrait photography.
- Wildlife photography.
- Night photography.
- Macro photography.
- Professional photography workflows.

The content should be searchable and connected to the recommendations.

#### F. Recommendation History

Users can:
- View previously analysed scenes.
- Compare recommendations.
- Save favourite configurations.
- Associate recommendations with a camera profile.
- Add personal notes.
- Delete their analysis history.

---

## 4. Functional Requirements

### FR-01: Camera Access

The application must:
- Access the smartphone camera through browser permissions.
- Prefer the rear-facing camera.
- Display a camera preview.
- Allow users to capture a still frame.
- Handle denied permissions and unavailable cameras.
- Stop camera tracks when the camera interface is closed.

### FR-02: Scene Understanding

The AI service must identify:

- Primary subject.
- Scene category.
- Number and type of relevant subjects where feasible.
- Indoor/outdoor environment.
- Lighting direction and quality.
- Approximate brightness conditions.
- Shadows and highlights.
- Moving versus stationary subjects.
- Potentially difficult exposure situations.
- Composition opportunities.

### FR-03: Camera Settings Recommendation

The system must produce recommendations for:

- Aperture.
- Shutter speed.
- ISO.
- Exposure mode.
- Focus mode.
- Focus area.
- Metering.
- White balance.
- Exposure compensation.
- Drive mode.
- Focal length.
- Stabilisation.
- Additional equipment.

Every recommendation must be constrained by the selected camera and lens profile.

### FR-04: Photography Intent

The user must be able to choose a creative objective.

Examples:
- Natural-looking photograph.
- Portrait with blurred background.
- Sharp landscape.
- Freeze movement.
- Capture motion trails.
- Low-light photograph.
- Cinematic appearance.
- Maximum detail.

Recommendations must change according to the selected objective.

### FR-05: Recommendation Explanation

Each recommendation must include:
- Recommended value.
- Reason for recommendation.
- Expected photographic result.
- Possible disadvantages.
- Suggested adjustment if the result is unsatisfactory.

### FR-06: Camera Compatibility

The application must never recommend settings outside the selected equipment's supported capabilities.

If a specific camera model is not available, the application must use a generic profile and clearly indicate assumptions.

### FR-07: Knowledge Retrieval

The system must use a photography knowledge repository containing:
- Photography fundamentals.
- Camera manuals.
- Manufacturer documentation.
- Lens specifications.
- Photography tutorials.
- Approved technical reference materials.
- The Digital Photography & Camera Master Handbook.

Retrieved information should support explanations and equipment-specific recommendations.

### FR-08: Recommendation History

Users must be able to save and retrieve their previous analyses.

### FR-09: User Feedback

Users should be able to indicate:
- Recommendation worked.
- Image was too bright.
- Image was too dark.
- Subject was blurry.
- Background blur was insufficient.
- Subject was not in focus.
- Noise was excessive.

Feedback may be used to improve subsequent recommendations.

---

## 5. Non-Functional Requirements

| Category | Requirement |
|---|---|
| Performance | Target analysis response within 5–10 seconds under normal network conditions. |
| Availability | Target 99.5% monthly availability for the initial production release. |
| Security | HTTPS, authenticated APIs and protected API credentials. |
| Privacy | No continuous camera streaming to the AI service by default. |
| Responsiveness | Support mobile, tablet and desktop layouts. |
| Compatibility | Support modern Android and iOS browsers, subject to browser API limitations. |
| Scalability | Stateless application services and scalable AI processing. |
| Maintainability | Modular services and configurable recommendation rules. |
| Accessibility | Accessible controls, contrast and screen-reader labels. |

---

## 6. AI Requirements

### 6.1 AI Responsibilities

The vision model should:
- Interpret the captured scene.
- Identify subjects and photographic context.
- Estimate visual lighting characteristics.
- Identify likely movement and composition challenges.
- Explain photographic considerations.

### 6.2 Recommendation Engine Responsibilities

The recommendation engine should:
- Apply photography principles.
- Evaluate camera and lens limitations.
- Generate technically valid exposure combinations.
- Prioritise the selected photographic intention.
- Detect conflicting recommendations.
- Return structured settings and explanations.

### 6.3 Knowledge Base Responsibilities

The knowledge base should:
- Store searchable photography information.
- Store camera and lens specifications.
- Retrieve model-specific operating instructions.
- Provide source references for technical claims.
- Distinguish official manufacturer documentation from general photography advice.

### 6.4 Important Accuracy Requirement

A single image cannot reliably reveal the actual scene luminance, camera exposure, exact subject speed or every photographic constraint.

Therefore:
- AI-generated scene descriptions must be treated as estimates.
- Camera metadata and user input should supplement image analysis.
- Recommendations should include confidence and assumptions.
- The system must avoid presenting estimates as measured facts.

---

## 7. MVP Scope

### Included in MVP

1. User registration and login.
2. Camera permission and live preview.
3. Still-frame capture.
4. Scene classification and visual analysis.
5. Camera and lens profile management.
6. Manual camera settings recommendations.
7. Creative intent selection.
8. Explanation of recommended settings.
9. Photography knowledge retrieval.
10. Saved analysis history.
11. Responsive PWA interface.

### Excluded from MVP

- Direct control of DSLR or mirrorless cameras.
- Automatic adjustment of a phone's native camera application.
- Continuous AI analysis of live video.
- Automatic photograph capture.
- Full RAW image editing.
- Social networking.
- Paid photography marketplace.
- AI-generated image editing.
- Advanced multi-camera synchronization.

---

## 8. Future Enhancements

### Phase 2: Intelligent Photography Coach
- Analyse photographs after capture.
- Compare actual results against recommendations.
- Identify exposure, focus and composition issues.
- Recommend corrective adjustments.
- Learn from user feedback.

### Phase 3: Advanced Camera Integration
- Native Android and iOS applications.
- Manual camera controls where device APIs permit.
- Supported external camera integrations.
- Bluetooth/Wi-Fi camera connectivity where manufacturer APIs permit.
- Camera-specific presets and direct control.

### Phase 4: Advanced Photography Intelligence
- Light metering assistance.
- Subject tracking guidance.
- Weather and golden-hour context.
- Landscape planning.
- Astrophotography planning.
- Long-exposure calculators.
- Depth-of-field and hyperfocal distance calculators.
- Personal photography learning plans.

---

## 9. Success Metrics

| Metric | Initial target |
|---|---|
| Successful camera initialization | 95%+ on supported devices |
| Successful scene analysis | 95%+ for valid inputs |
| Typical analysis response | 5–10 seconds |
| Valid camera-compatible recommendations | 99%+ against supported profile constraints |
| User-rated useful recommendations | 80%+ |
| Recommendation explanation availability | 100% |
| Camera permission error handling | All known error categories handled |

These are proposed engineering targets, not measured performance claims.

---

## 10. Product Risks

| Risk | Mitigation |
|---|---|
| AI recommends incorrect settings | Use a deterministic exposure and compatibility engine. |
| Camera model information is incomplete | Maintain verified equipment profiles and generic fallbacks. |
| Lighting cannot be accurately inferred from images | Ask for additional context and provide confidence ranges. |
| AI response costs increase | Analyse captured frames instead of continuous video. |
| Browser camera compatibility varies | Feature detection and device-specific fallback UX. |
| Outdated camera manuals | Version and periodically review knowledge sources. |
| User mistakes an estimate for a guaranteed exposure | Clearly label recommendations as starting points and provide adjustment guidance. |

---

## 11. Product Acceptance Criteria

The MVP is ready for release when:

1. A user can access the rear camera on a supported mobile browser.
2. A user can capture a scene.
3. The system can classify the scene and identify relevant photographic conditions.
4. A user can select a camera and lens.
5. The system generates settings within the equipment's known limits.
6. The user can select different photographic intentions.
7. The application produces explanations for recommended settings.
8. The application retrieves relevant photography knowledge.
9. The user can save and revisit analyses.
10. The application works on supported mobile and desktop browsers.
11. Camera access and image-processing privacy controls work correctly.
12. AI or network failures produce useful fallback messages.
