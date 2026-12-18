# Technical Design Document (TDD)
## AI Photography Assistant – SceneSense

**Version:** 1.0  
**Architecture:** Modular full-stack web application  
**Frontend:** Next.js / React / TypeScript  
**Backend:** Java 21 / Spring Boot  
**Database:** MongoDB Atlas  
**AI:** OpenAI Responses API with vision-capable models  
**Deployment:** AWS

---

## 1. Technical Overview

### 1.1 Architecture Objectives

The architecture must support:

- Smartphone camera access.
- Image capture and preprocessing.
- AI-powered visual scene analysis.
- Photography knowledge retrieval.
- Camera and lens capability management.
- Deterministic camera settings calculation.
- Structured AI recommendations.
- User history and preferences.
- Future native camera integration.

The most important architectural decision is to separate scene understanding from camera settings calculation.

**The AI model understands the scene. The recommendation engine determines technically valid camera settings.**

The AI model should not independently invent arbitrary combinations of camera settings.

---

## 2. Technology Stack

### Frontend

| Technology | Purpose |
|---|---|
| Next.js | Application framework |
| React | Component architecture |
| TypeScript | Type safety |
| Tailwind CSS | Styling |
| shadcn/ui | UI components |
| Web MediaDevices API | Smartphone camera access |
| Canvas API | Frame extraction and image resizing |
| TanStack Query | API state management |
| React Hook Form | Equipment and preference forms |
| Zod | Client-side validation |

### Backend

| Technology | Purpose |
|---|---|
| Java 21 | Backend runtime |
| Spring Boot 3.x | REST API |
| Spring Security | Authentication and authorization |
| Spring Data MongoDB | Database integration |
| Spring Validation | Request validation |
| Spring AI or official OpenAI Java SDK | AI integration abstraction |
| WebClient | External API communication |
| Spring Actuator | Health monitoring |

Use the currently supported Spring Boot release compatible with the selected Java runtime when implementation begins.

### Database and Infrastructure

| Technology | Purpose |
|---|---|
| MongoDB Atlas | User, equipment and analysis data |
| AWS S3 | Optional image and knowledge document storage |
| AWS EC2 / ECS | Backend deployment |
| AWS CloudFront | Static asset delivery |
| AWS SES | Transactional emails |
| AWS Secrets Manager | API keys and secrets |
| Redis | Optional caching and rate limiting |
| OpenAI API | Visual intelligence and explanation |

### AI and Knowledge Retrieval

- OpenAI Responses API.
- Vision-capable model.
- Structured Outputs.
- Vector search / retrieval-augmented generation (RAG).
- Embeddings for photography knowledge retrieval.
- Official camera documentation.

The model identifier must be configurable through environment variables rather than hardcoded throughout the application.

---

## 3. High-Level Architecture

```mermaid
flowchart TD
    U[User] --> FE[Next.js PWA]
    FE --> CAM[Phone Camera]
    CAM --> CAP[Frame Capture and Compression]
    CAP --> API[Spring Boot API]

    API --> AUTH[Authentication]
    API --> PROFILE[Camera and Lens Profiles]
    API --> SCENE[Scene Analysis Service]

    SCENE --> OPENAI[OpenAI Vision API]
    SCENE --> KB[Photography Knowledge Retrieval]

    OPENAI --> FACTS[Scene Facts]
    KB --> RULES[Photography Rule Engine]
    PROFILE --> RULES
    FACTS --> RULES

    RULES --> EXP[Exposure Calculator]
    EXP --> VALID[Compatibility Validator]
    VALID --> RESULT[Recommendation Response]

    RESULT --> FE
    API --> DB[(MongoDB Atlas)]
    API --> S3[(Optional AWS S3)]
```

### Architectural Principle

The AI model must not be the sole authority for numeric settings.

A deterministic rule engine validates:
- Aperture availability.
- ISO range.
- Shutter speed range.
- Lens focal length.
- Camera mode support.
- Stabilisation availability.
- User's creative intent.

The AI can propose photographic goals, but the rule engine validates and calculates feasible settings.

---

## 4. Main Application Modules

### 4.1 Authentication Module

Responsibilities:
- Registration.
- Login.
- Logout.
- JWT access tokens.
- Refresh token management.
- User profile management.
- Role-based access.

Suggested roles:
- USER
- ADMIN
- CONTENT_MANAGER

### 4.2 Camera Module

Responsibilities:
- Retrieve camera manufacturers.
- Retrieve supported camera models.
- Manage user equipment.
- Retrieve camera capability specifications.
- Validate settings against camera capabilities.

### 4.3 Lens Module

Responsibilities:
- Lens manufacturer catalogue.
- Lens model catalogue.
- Focal length.
- Maximum and minimum aperture.
- Stabilisation support.
- Camera mount compatibility.

### 4.4 Scene Analysis Module

Responsibilities:
- Receive captured image.
- Validate image type and size.
- Generate image preview.
- Send image to vision model.
- Parse structured scene information.
- Calculate confidence and uncertainty.

### 4.5 Photography Intelligence Module

Responsibilities:
- Retrieve relevant photography guidance.
- Apply photographic principles.
- Generate exposure combinations.
- Validate camera compatibility.
- Generate alternative creative settings.

### 4.6 Recommendation Module

Responsibilities:
- Generate primary recommendation.
- Generate alternative recommendations.
- Explain settings.
- Provide adjustment guidance.
- Store recommendation history.

### 4.7 Knowledge Management Module

Responsibilities:
- Ingest PDFs.
- Extract documentation text.
- Chunk documents.
- Generate embeddings.
- Index content.
- Retrieve relevant information.
- Track source URLs, versions and publication dates.

---

## 5. Scene Analysis Pipeline

### Step 1: Capture

The frontend accesses the rear camera using:

```typescript
const stream = await navigator.mediaDevices.getUserMedia({
  video: {
    facingMode: { ideal: "environment" },
    width: { ideal: 1920 },
    height: { ideal: 1080 }
  },
  audio: false
});
```

The application displays the video stream in a preview component.

Camera permission is requested only when the user activates the camera feature.

### Step 2: Extract Frame

Capture a still image from the video stream using an HTML canvas.

Processing:
- Capture frame.
- Correct orientation.
- Resize to a configurable analysis resolution.
- Compress to JPEG or WebP.
- Strip unnecessary metadata.
- Validate file size.
- Upload to backend.

The original photograph should not be permanently stored unless the user explicitly chooses to save it.

### Step 3: Backend Validation

Validate:
- Supported MIME types.
- File dimensions.
- File size.
- User authentication.
- Request limits.
- Image decoding.
- Malformed or unsupported content.

Reject unsupported files before making an AI request.

### Step 4: AI Scene Analysis

Send the captured frame to a vision-capable OpenAI model using the Responses API.

Expected scene analysis structure:

```json
{
  "sceneCategory": "landscape",
  "primarySubject": "mountain range",
  "secondarySubjects": ["lake", "trees"],
  "environment": "outdoor",
  "lighting": {
    "quality": "soft",
    "direction": "side-lit",
    "estimatedBrightness": "medium",
    "contrast": "medium",
    "confidence": 0.82
  },
  "movement": {
    "primarySubject": "stationary",
    "otherMovement": "possible water movement"
  },
  "photographicChallenges": [
    "bright sky",
    "dark foreground"
  ],
  "compositionSuggestions": [
    "include foreground interest",
    "maintain a level horizon"
  ],
  "uncertainties": [
    "actual scene luminance cannot be measured from the preview alone"
  ]
}
```

This is a conceptual output schema. The production schema must use validated enums and structured output constraints.

### Step 5: Retrieve Photography Knowledge

Search the knowledge repository using:
- Detected scene category.
- Primary subject.
- Lighting conditions.
- Creative intention.
- Camera model.
- Lens model.
- Requested photographic technique.

Example query:

"Recommended exposure strategy for mountain landscapes with a bright sky and shaded foreground using an APS-C camera and a 16–50 mm lens."

Return relevant knowledge passages and their source references.

### Step 6: Generate Recommendations

The recommendation engine receives:

```text
Scene facts
+
User camera profile
+
User lens profile
+
Creative intent
+
Photography rules
+
User preferences
```

It then calculates and validates camera settings.

### Step 7: Return Results

The frontend receives:
- Scene description.
- Primary recommendation.
- Alternative settings.
- Explanation.
- Confidence and assumptions.
- Equipment recommendations.
- Knowledge references.

---

## 6. Camera Settings Recommendation Engine

This is the application's most important domain-specific component.

### 6.1 Engine Design

The recommendation engine should consist of:

1. Scene classification adapter.
2. Creative intent resolver.
3. Camera capability resolver.
4. Exposure calculator.
5. Focus recommendation engine.
6. Lighting recommendation engine.
7. Compatibility validator.
8. Recommendation ranking engine.

### 6.2 Exposure Calculation

Exposure depends on:

- Scene brightness.
- Aperture.
- Shutter speed.
- ISO.
- Exposure compensation.
- Lens transmission.
- Camera metering and processing.

The engine should work with exposure values rather than blindly assigning settings.

The simplified exposure relationship is:

\[
EV_{100} =
\log_2\left(\frac{N^2}{t}\right)
-
\log_2\left(\frac{ISO}{100}\right)
\]

Where:

- N = f-number.
- t = shutter time in seconds.
- ISO = sensitivity setting.

This relationship is useful for calculating equivalent exposures. However, it does not reveal the actual scene brightness from an ordinary preview image.

The scene brightness estimate must be treated as approximate unless calibrated sensor measurements or trusted exposure metadata are available.

### 6.3 Recommendation Strategy

Example:

Detected scene:
- Mountain landscape.
- Stationary subject.
- Bright sky.
- Dark foreground.
- User wants maximum landscape detail.

Camera:
- APS-C.
- 16–50 mm lens.
- Aperture range f/3.5–f/22.
- ISO range 100–12800.

Potential recommendation:

| Setting | Recommendation |
|---|---|
| Mode | Aperture Priority / Manual |
| Aperture | f/8 |
| Shutter | Meter-dependent |
| ISO | 100–400 |
| Focus | Single AF / manual |
| Metering | Matrix / Evaluative |
| White balance | Daylight / Auto |
| Exposure | Evaluate highlights; consider bracketing |
| Support | Tripod if shutter is slow |

The shutter speed must not be invented from the scene label. It should be calculated from a reliable exposure measurement, or presented as a value to confirm using the camera meter.

### 6.4 Creative Intent Profiles

Each intent changes the priority weights.

**Portrait**
- Background separation.
- Eye focus.
- Subject sharpness.
- Suitable shutter speed.

**Landscape**
- Depth of field.
- Highlight preservation.
- Low ISO.
- Focus placement.

**Wildlife**
- Fast shutter.
- Continuous autofocus.
- Subject tracking.
- Burst mode.

**Night photography**
- Exposure duration.
- Noise management.
- Manual focus.
- Tripod support.

**Motion photography**
- Shutter priority.
- Subject movement.
- Panning or freezing.

### 6.5 Recommendation Ranking

Each candidate setting combination receives a score.

Example:

\[
Score =
w_1S + w_2Q + w_3N + w_4C + w_5I
\]

Where:
- S = subject sharpness suitability.
- Q = desired depth-of-field suitability.
- N = noise suitability.
- C = camera compatibility.
- I = creative-intent suitability.

Weights depend on the user's selected objective.

Invalid combinations must be rejected before ranking.

---

## 7. OpenAI Integration

### 7.1 API Selection

Use the OpenAI Responses API for:
- Image understanding.
- Scene classification.
- Structured scene extraction.
- Contextual explanations.
- Optional retrieval-assisted responses.

Official documentation:

https://developers.openai.com/api/docs/guides/images-vision

https://developers.openai.com/api/reference/responses/overview

### 7.2 Vision Analysis

The backend should submit:
- Captured image.
- Scene analysis instructions.
- Selected camera details where useful.
- User's creative intent.
- Required output schema.

Use image detail settings according to the task and model capabilities.

Do not send continuous video frames to the AI model in the MVP.

### 7.3 Structured Outputs

Use a JSON Schema to enforce a predictable response structure.

Official reference:

https://developers.openai.com/api/docs/guides/structured-outputs

The application should reject:
- Missing required fields.
- Invalid enums.
- Unsupported numeric values.
- Invalid confidence values.
- Unexpected response structures.

### 7.4 Model Configuration

Store configuration externally:

```properties
OPENAI_API_KEY=${OPENAI_API_KEY}
OPENAI_MODEL=${OPENAI_MODEL}
OPENAI_TIMEOUT_SECONDS=30
OPENAI_MAX_RETRIES=2
```

Use a model that supports the required vision and structured-output features.

Model names and availability should be checked against current OpenAI documentation before deployment.

### 7.5 Prompt Design

System prompt responsibilities:

- Act as a professional photography analyst.
- Identify visible scene characteristics.
- Separate observations from assumptions.
- Never claim to know exact scene luminance from a normal JPEG preview.
- Never invent camera capabilities.
- Never invent shutter speeds or aperture values as measured facts.
- Return structured data.
- Identify uncertainty.
- Prioritise the selected photographic intention.

The vision model should return scene facts, not unrestricted final camera settings.

---

## 8. Knowledge Base and RAG Architecture

### 8.1 Knowledge Sources

Initial sources:

1. Digital Photography & Camera Master Handbook.
2. Official Canon camera manuals.
3. Official Sony camera manuals.
4. Official Nikon camera manuals.
5. Official Fujifilm camera manuals.
6. Panasonic Lumix documentation.
7. OM System documentation.
8. Ricoh camera documentation.
9. General photography reference material.
10. Approved photography educational resources.

### 8.2 Ingestion Pipeline

```mermaid
flowchart TD
    A[PDF / URL / Documentation] --> B[Source Validation]
    B --> C[Text Extraction]
    C --> D[Cleaning and Normalisation]
    D --> E[Semantic Chunking]
    E --> F[Embedding Generation]
    F --> G[Vector Index]
    G --> H[Retrieval]
    H --> I[Context Assembly]
    I --> J[AI Explanation]
```

### 8.3 Document Metadata

Each knowledge chunk should include:

- Document ID.
- Source title.
- Manufacturer.
- Camera model.
- Topic.
- Document version.
- Publication date where available.
- Page number.
- Source URL.
- Verification status.
- Content hash.

### 8.4 Retrieval Strategy

Use hybrid retrieval where available:

- Semantic vector similarity.
- Keyword search.
- Manufacturer filtering.
- Camera model filtering.
- Topic filtering.

Rank official manufacturer documentation above general educational material for model-specific operations.

### 8.5 Copyright and Source Management

Only ingest documents that the application is permitted to use.

Respect manufacturer terms, copyright and document access restrictions.

Prefer official public documentation links and store references rather than redistributing restricted manuals.

---

## 9. Database Design

MongoDB collections:

### users

```json
{
  "_id": "ObjectId",
  "email": "user@example.com",
  "passwordHash": "...",
  "displayName": "User",
  "roles": ["USER"],
  "preferences": {
    "experienceLevel": "BEGINNER",
    "preferredUnits": "METRIC"
  },
  "createdAt": "ISODate",
  "updatedAt": "ISODate"
}
```

### camera_models

> **As built (Phase 4):** the catalogue is versioned JSON in the repo, not MongoDB collections ([ADR-0009](adr/0009-catalogue-in-repo-files.md)); its shape is in [PHASE-4-PLAN §3](PHASE-4-PLAN.md#3-catalogue-data). The `camera_models` and `lenses` sketches below are kept for history.

```json
{
  "_id": "ObjectId",
  "brand": "Canon",
  "model": "EOS R50",
  "sensorFormat": "APS-C",
  "sensorCropFactor": 1.6,
  "supportedModes": ["AUTO", "P", "AV", "TV", "M"],
  "isoRange": {
    "minimum": 100,
    "maximum": 32000
  },
  "shutterRange": {
    "minimumSeconds": 30,
    "maximumSeconds": 1,
    "maximumReciprocal": 4000
  },
  "mount": "RF-S",
  "specificationSource": "official-documentation-url",
  "verified": true,
  "specificationVersion": "1.0"
}
```

### lenses

```json
{
  "_id": "ObjectId",
  "brand": "Canon",
  "model": "RF-S 18-45mm F4.5-6.3 IS STM",
  "mount": "RF-S",
  "focalLength": {
    "minimumMm": 18,
    "maximumMm": 45
  },
  "maximumAperture": {
    "wideEnd": 4.5,
    "teleEnd": 6.3
  },
  "minimumAperture": 22,
  "stabilization": true,
  "verified": true
}
```

### user_equipment

```json
{
  "_id": "ObjectId",
  "userId": "ObjectId",
  "cameraModelId": "ObjectId",
  "lensIds": ["ObjectId"],
  "nickname": "My Travel Camera",
  "isDefault": true,
  "createdAt": "ISODate"
}
```

### scene_analyses

```json
{
  "_id": "ObjectId",
  "userId": "ObjectId",
  "cameraProfileId": "ObjectId",
  "sceneCategory": "LANDSCAPE",
  "sceneFacts": {},
  "creativeIntent": "MAXIMUM_DETAIL",
  "recommendation": {},
  "confidence": 0.82,
  "knowledgeSources": [],
  "processingStatus": "COMPLETED",
  "createdAt": "ISODate"
}
```

### knowledge_documents

```json
{
  "_id": "ObjectId",
  "title": "Camera User Manual",
  "sourceType": "MANUFACTURER_MANUAL",
  "manufacturer": "Canon",
  "cameraModel": "EOS R50",
  "sourceUrl": "...",
  "version": "1.0",
  "verificationStatus": "VERIFIED",
  "ingestedAt": "ISODate"
}
```

Knowledge chunks and embeddings may be stored separately or in a dedicated vector index.

---

## 10. REST API Design

Base URL:

`/api/v1`

### Authentication

| Method | Endpoint | Purpose |
|---|---|---|
| POST | `/auth/register` | Register user |
| POST | `/auth/login` | Login |
| POST | `/auth/refresh` | Refresh access token |
| POST | `/auth/logout` | Logout |

### Camera and Lens

| Method | Endpoint | Purpose |
|---|---|---|
| GET | `/cameras/brands` | List manufacturers |
| GET | `/cameras` | Search camera models |
| GET | `/cameras/{id}` | Retrieve specifications |
| GET | `/lenses` | Search lenses |
| POST | `/equipment` | Add equipment |
| GET | `/equipment` | List user equipment |
| PUT | `/equipment/{id}` | Update equipment |
| DELETE | `/equipment/{id}` | Remove equipment |

### Scene Analysis

| Method | Endpoint | Purpose |
|---|---|---|
| POST | `/scene-analyses` | Submit an image for analysis |
| GET | `/scene-analyses/{id}` | Retrieve an analysis |
| GET | `/scene-analyses` | Retrieve analysis history |
| DELETE | `/scene-analyses/{id}` | Delete an analysis |

### Recommendations

| Method | Endpoint | Purpose |
|---|---|---|
| POST | `/recommendations` | Generate settings from scene facts |
| POST | `/recommendations/{id}/alternatives` | Generate alternative creative settings |
| POST | `/recommendations/{id}/feedback` | Submit result feedback |

### Knowledge

| Method | Endpoint | Purpose |
|---|---|---|
| GET | `/knowledge/search` | Search photography resources |
| GET | `/knowledge/topics` | Retrieve learning topics |
| GET | `/knowledge/sources/{id}` | Retrieve source metadata |

---

## 11. API Request and Response Contracts

### Scene Analysis Request

`POST /api/v1/scene-analyses`

Content type: `multipart/form-data`

Fields:
- image: captured JPEG/WebP.
- cameraProfileId: selected equipment profile.
- lensId: selected lens.
- creativeIntent: desired photographic outcome.
- additionalContext: optional user description.

### Scene Analysis Response

```json
{
  "analysisId": "analysis_123",
  "status": "COMPLETED",
  "scene": {
    "category": "LANDSCAPE",
    "primarySubject": "Mountain range",
    "lighting": "SOFT",
    "movement": "STATIONARY",
    "challenges": [
      "HIGH_DYNAMIC_RANGE"
    ]
  },
  "recommendation": {
    "mode": "APERTURE_PRIORITY",
    "aperture": "f/8",
    "shutterSpeed": null,
    "iso": 100,
    "focusMode": "AF_S",
    "meteringMode": "EVALUATIVE",
    "whiteBalance": "DAYLIGHT",
    "exposureCompensation": 0,
    "additionalAdvice": [
      "Check highlight clipping",
      "Use a tripod if the shutter becomes slow"
    ]
  },
  "assumptions": [
    "Actual scene brightness has not been measured"
  ],
  "confidence": {
    "sceneClassification": 0.91,
    "lightingClassification": 0.82,
    "exposureRecommendation": 0.65
  },
  "sources": []
}
```

The example is illustrative. Null values must be supported for settings that cannot yet be calculated reliably.

### Error Response

```json
{
  "timestamp": "2026-12-09T10:00:00Z",
  "status": 422,
  "code": "UNSUPPORTED_CAMERA_PROFILE",
  "message": "The selected camera profile is incomplete.",
  "details": []
}
```

---

## 12. Frontend Architecture

Suggested project structure:

```text
scenesense-frontend/
├── app/
│   ├── dashboard/
│   ├── analyzer/
│   ├── equipment/
│   ├── learning/
│   ├── history/
│   └── settings/
│
├── components/
│   ├── camera/
│   │   ├── CameraPreview.tsx
│   │   ├── CameraControls.tsx
│   │   └── CaptureFrame.tsx
│   ├── analysis/
│   │   ├── SceneSummary.tsx
│   │   ├── SettingsCard.tsx
│   │   └── AlternativeSettings.tsx
│   └── common/
│
├── hooks/
│   ├── useCamera.ts
│   ├── useSceneAnalysis.ts
│   └── useEquipment.ts
│
├── services/
│   ├── api.ts
│   ├── camera.service.ts
│   └── analysis.service.ts
│
├── schemas/
├── types/
├── utils/
└── styles/
```

### Camera Hook Responsibilities

`useCamera()` should:
- Request camera access.
- Prefer rear-facing camera.
- Manage MediaStream lifecycle.
- Capture still frames.
- Handle camera switching.
- Stop camera tracks on unmount.
- Handle browser permission errors.
- Detect supported media capabilities.

Do not assume all browsers expose the same camera controls. The web camera API generally provides video capture capabilities, not universal DSLR-style manual exposure controls.

---

## 13. Backend Architecture

Suggested package structure:

```text
com.scenesense
├── auth/
├── users/
├── equipment/
│   ├── camera/
│   └── lens/
├── scene/
├── ai/
│   ├── openai/
│   ├── prompts/
│   └── schemas/
├── photography/
│   ├── exposure/
│   ├── focus/
│   ├── lighting/
│   └── recommendation/
├── knowledge/
│   ├── ingestion/
│   ├── retrieval/
│   └── sources/
├── history/
├── feedback/
├── common/
└── config/
```

Use interfaces around AI providers and knowledge retrieval so that the underlying model or vector database can be changed without rewriting the business logic.

---

## 14. Security and Privacy

### Camera Privacy

- Request permission only when required.
- Clearly indicate when the camera is active.
- Stop the camera stream when the user exits the analyzer.
- Do not record video in the background.
- Do not upload continuous frames in the MVP.
- Delete temporary uploaded images after processing unless explicitly saved.

### API Security

- Never expose OpenAI API keys in frontend code.
- Validate every incoming request.
- Enforce authentication and ownership checks.
- Use rate limiting.
- Restrict image upload sizes.
- Validate file contents, not only MIME type.
- Prevent unauthorized access to stored images.
- Encrypt transport using HTTPS.
- Keep credentials in AWS Secrets Manager.

### Data Privacy

Users must be informed:
- What image data is uploaded.
- Why the image is processed.
- Whether it is retained.
- How to delete their analysis history.

Review OpenAI API data handling and retention settings before production deployment.

> **As built (Phase 7 step 7a):** the captured frame is sent to OpenAI for the analysis and never stored. Each analysis's scene facts and optional description are kept in the user's history until the user deletes them; a small thumbnail (≤ 320 px, ≤ 40 KB) is kept only when the user chooses to for that analysis. Saved recommendations keep the request and the response as shown. Deleting an analysis removes it with its saved recommendations, note, feedback and thumbnail; cost records stay without a link to it. Nothing expires automatically ([PHASE-7-PLAN](PHASE-7-PLAN.md) H4, H6, H7). In the app, the captured-frame screen says the analysis is kept in history, the thumbnail box explains what is kept, and results say "Saved to your history" with Delete (step 7b).

---

## 15. Performance and Cost Optimisation

### AI Cost Controls

1. Capture a single still image rather than continuously streaming frames.
2. Resize images before upload.
3. Use lower image detail for basic scene classification where sufficient.
4. Use higher image detail only when the task requires it.
5. Cache static photography knowledge retrieval.
6. Avoid repeated scene analysis when only a minor preference changes.
7. Calculate alternative exposure settings locally whenever possible.
8. Apply per-user rate limits.
9. Record token usage and image-analysis cost.

Image inputs consume model input tokens, so image size and detail settings should be included in cost monitoring.

Official reference:
https://developers.openai.com/api/docs/guides/images-vision

---

## 16. Testing Strategy

### Frontend Testing

- Camera permission accepted.
- Camera permission denied.
- Camera unavailable.
- Rear/front camera switching.
- Still-frame capture.
- Camera cleanup.
- Image upload validation.
- Responsive layouts.

### Backend Testing

- Authentication and authorization.
- Equipment CRUD.
- Camera compatibility validation.
- Image upload validation.
- AI response parsing.
- Recommendation calculations.
- Knowledge retrieval.
- Error handling.
- Rate limiting.

### AI Evaluation

Build a curated evaluation dataset covering:

- Bright landscapes.
- Backlit portraits.
- Indoor low-light scenes.
- Moving subjects.
- Wildlife.
- Night photography.
- Macro photography.
- High-contrast scenes.
- Mixed lighting.

For each test case, maintain:
- Reference scene description.
- Expected scene classification.
- Camera and lens profile.
- Expert-reviewed settings range.
- Expected explanation.
- Known uncertainties.

Evaluate:
- Scene classification accuracy.
- Correctness of scene attributes.
- Compatibility of recommendations.
- Exposure plausibility.
- Explanation quality.
- Confidence calibration.

A technically valid recommendation is not automatically a visually optimal recommendation. Include human photography review in evaluation.

---

## 17. Deployment Architecture

Suggested AWS deployment:

```mermaid
flowchart TD
    USER[Mobile / Desktop Browser]
    USER --> CF[CloudFront]
    CF --> FE[Next.js Application]
    FE --> ALB[Application Load Balancer]
    ALB --> BE[Spring Boot Service]
    BE --> DB[(MongoDB Atlas)]
    BE --> AI[OpenAI API]
    BE --> S3[AWS S3]
    BE --> SM[AWS Secrets Manager]
    BE --> OBS[Monitoring and Logs]
```

Deployment considerations:
- HTTPS everywhere.
- Environment-specific configurations.
- Separate development, staging and production environments.
- CI/CD pipeline.
- Database backups.
- Application health checks.
- Centralised logs.
- API monitoring.
- AI usage and cost monitoring.

---

## 18. Implementation Roadmap

### Phase 1 – Foundation

- Initialize frontend and backend.
- Configure MongoDB.
- Implement authentication.
- Create base UI.
- Configure API communication.
- Establish deployment environments.

### Phase 2 – Camera Integration

- Build camera preview.
- Implement permission handling.
- Capture still images.
- Implement image resizing and validation.
- Test Android and iOS browsers.

### Phase 3 – AI Scene Analysis

- Integrate OpenAI Responses API.
- Implement vision prompts.
- Define structured output schemas.
- Build scene analysis service.
- Implement confidence and uncertainty handling.

### Phase 4 – Camera Equipment

- Create camera and lens database.
- Implement equipment management.
- Import verified specifications.
- Build capability validation.

### Phase 5 – Photography Intelligence

- Implement exposure calculations.
- Implement creative intent profiles.
- Build recommendation ranking.
- Add focus and lighting recommendations.
- Implement camera compatibility checks.

### Phase 6 – Knowledge Base

- Ingest photography handbook.
- Add manufacturer documentation.
- Implement chunking and embeddings.
- Implement hybrid retrieval.
- Display references in the UI.

### Phase 7 – History and Feedback

- Save analyses.
- Display analysis history.
- Add feedback functionality.
- Implement deletion and privacy controls.

### Phase 8 – Testing and Release

- Run automated tests.
- Validate AI outputs.
- Perform device compatibility testing.
- Conduct photography expert review.
- Deploy production release.

---

## 19. Key Technical Decisions

| Decision | Selected approach | Reason |
|---|---|---|
| Application | Responsive PWA | Web-first development and broad accessibility |
| Camera access | Web MediaDevices API | Native browser camera permission and preview |
| AI | OpenAI Responses API | Image understanding and structured outputs |
| Recommendation | Deterministic rule engine + AI | Prevent unsupported or incompatible settings |
| Knowledge | RAG | Retrieve trusted photography and equipment documentation |
| Backend | Spring Boot | Modular API and domain logic |
| Frontend | Next.js | Modern React-based responsive application |
| Database | MongoDB Atlas | Flexible equipment and analysis records |
| Image storage | Temporary processing; optional S3 | Privacy-conscious image handling |
| Deployment | AWS | Scalable application infrastructure |

---

## 20. Final Technical Recommendation

The most important implementation decision is to avoid building this as a simple image-to-ChatGPT-to-settings pipeline.

That approach may produce convincing explanations but unreliable exposure values.

Instead, implement SceneSense as three cooperating systems:

**1. Visual Intelligence**
Understands what is visible and identifies the photographic challenges.

**2. Photography Knowledge**
Retrieves verified principles, camera specifications and operating instructions.

**3. Settings Intelligence**
Calculates and validates practical settings against exposure principles, equipment limits and user intent.

Together, these systems form a photography assistant that is useful to beginners while remaining technically credible for experienced photographers.
