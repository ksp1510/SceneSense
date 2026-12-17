import type {
  APPARENT_BRIGHTNESS,
  CHALLENGE,
  CONFIDENCE,
  CONTRAST,
  DISTANCE,
  ENVIRONMENT,
  IMAGE_ISSUE,
  LIGHT_DIRECTION,
  LIGHT_QUALITY,
  LIGHT_SOURCE,
  MOTION,
  SCENE_CATEGORY,
  SUBJECT_KIND,
} from "./schemas";

/** Display names for scene-fact enums. Typed so a new enum value fails type-checking here. */
type Labels<T extends readonly string[]> = Record<T[number], string>;

export const sceneCategoryLabels: Labels<typeof SCENE_CATEGORY> = {
  LANDSCAPE: "Landscape",
  CITYSCAPE: "Cityscape",
  ARCHITECTURE: "Architecture",
  INTERIOR: "Interior",
  PORTRAIT: "Portrait",
  GROUP: "Group",
  STREET: "Street",
  WILDLIFE: "Wildlife",
  PET: "Pet",
  SPORTS_ACTION: "Sports and action",
  EVENT_PERFORMANCE: "Event or performance",
  MACRO_CLOSE_UP: "Macro or close-up",
  FOOD: "Food",
  STILL_LIFE: "Still life",
  NIGHT_SKY: "Night sky",
  OTHER: "Other",
};

export const environmentLabels: Labels<typeof ENVIRONMENT> = {
  INDOOR: "Indoors",
  OUTDOOR: "Outdoors",
  UNCERTAIN: "Unclear",
};

export const subjectKindLabels: Labels<typeof SUBJECT_KIND> = {
  PERSON: "Person",
  PEOPLE: "People",
  ANIMAL: "Animal",
  BIRD: "Bird",
  VEHICLE: "Vehicle",
  BUILDING: "Building",
  LANDSCAPE_FEATURE: "Landscape feature",
  PLANT: "Plant",
  FOOD: "Food",
  OBJECT: "Object",
  SKY: "Sky",
  NONE_CLEAR: "No clear subject",
};

export const distanceLabels: Labels<typeof DISTANCE> = {
  VERY_CLOSE: "Very close",
  CLOSE: "Close",
  MEDIUM: "Medium distance",
  FAR: "Far",
  VERY_FAR: "Very far",
  UNKNOWN: "Unknown",
};

export const lightSourceLabels: Labels<typeof LIGHT_SOURCE> = {
  DIRECT_SUN: "Direct sun",
  OVERCAST: "Overcast",
  OPEN_SHADE: "Open shade",
  GOLDEN_HOUR: "Golden hour",
  BLUE_HOUR: "Blue hour",
  NIGHT_ARTIFICIAL: "Night, artificial light",
  NIGHT_NATURAL: "Night, natural light",
  INDOOR_ARTIFICIAL: "Indoor artificial light",
  INDOOR_WINDOW: "Window light",
  MIXED: "Mixed",
  UNKNOWN: "Unknown",
};

export const lightQualityLabels: Labels<typeof LIGHT_QUALITY> = {
  HARD: "Hard",
  SOFT: "Soft",
  MIXED: "Mixed",
  UNKNOWN: "Unknown",
};

export const lightDirectionLabels: Labels<typeof LIGHT_DIRECTION> = {
  FRONT: "Front",
  SIDE: "Side",
  BACK: "Back",
  TOP: "Overhead",
  DIFFUSE: "Diffuse",
  MIXED: "Mixed",
  UNKNOWN: "Unknown",
};

export const brightnessLabels: Labels<typeof APPARENT_BRIGHTNESS> = {
  VERY_DARK: "Very dark",
  DARK: "Dark",
  MEDIUM: "Medium",
  BRIGHT: "Bright",
  VERY_BRIGHT: "Very bright",
};

export const contrastLabels: Labels<typeof CONTRAST> = {
  LOW: "Low",
  MEDIUM: "Medium",
  HIGH: "High",
};

export const motionLabels: Labels<typeof MOTION> = {
  STATIONARY: "Stationary",
  SLOW: "Slow",
  MODERATE: "Moderate",
  FAST: "Fast",
  UNPREDICTABLE: "Unpredictable",
  UNKNOWN: "Unknown",
};

export const challengeLabels: Labels<typeof CHALLENGE> = {
  HIGH_DYNAMIC_RANGE: "High dynamic range",
  BACKLIGHT: "Backlight",
  LOW_LIGHT: "Low light",
  MIXED_COLOUR_TEMPERATURE: "Mixed colour temperature",
  FAST_MOTION: "Fast motion",
  DISTANT_SUBJECT: "Distant subject",
  BUSY_BACKGROUND: "Busy background",
  REFLECTIONS: "Reflections",
  HAZE_OR_FOG: "Haze or fog",
  WIND_MOVEMENT: "Wind movement",
  LOW_CONTRAST: "Low contrast",
  CAMERA_SHAKE_RISK: "Camera shake risk",
};

export const imageIssueLabels: Labels<typeof IMAGE_ISSUE> = {
  TOO_DARK: "Too dark",
  TOO_BRIGHT: "Too bright",
  MOTION_BLUR: "Motion blur",
  OUT_OF_FOCUS: "Out of focus",
  OBSTRUCTED: "Obstructed",
  NO_CLEAR_SCENE: "No clear scene",
};

/** Confidence as the user reads it: LOW is shown as uncertain, not just "low". */
export const confidenceLabels: Labels<typeof CONFIDENCE> = {
  LOW: "Uncertain",
  MEDIUM: "Likely",
  HIGH: "Confident",
};
