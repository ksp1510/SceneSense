---
slug: metering
title: Metering
topic: METERING
summary: How the camera measures light, why it is sometimes wrong, and how to correct it.
status: DRAFT
version: 1
sources: scenesense-guides, wp-light-meter, wp-metering-mode, wp-sunny-16, wp-image-histogram
---

## What the meter assumes {#meter-assumption settings=METERING,EXPOSURE_COMPENSATION}

Your camera measures the light reflected from the scene and suggests an exposure. Its meter is calibrated for an average scene: it sets the exposure so that what it measures comes out as a medium tone.

Most of the time that works. It fails when the scene is not average. A frame full of snow or a white wall gets made medium and comes out too dark; a frame full of dark rock tends to come out too light.

## Metering modes {#metering-modes settings=METERING}

- Multi-zone metering (matrix or evaluative) measures many areas of the frame and weighs them. The best general choice.
- Centre-weighted metering favours the middle of the frame. Predictable when the subject is central.
- Spot metering measures a small area only. Precise for a subject in very different light from its surroundings, such as a performer under a spotlight.

## Exposure compensation {#exposure-compensation settings=EXPOSURE_COMPENSATION,METERING challenges=BACKLIGHT,HIGH_DYNAMIC_RANGE}

Exposure compensation tells the camera to make the picture brighter or darker than its meter suggests, in stops. Use plus for bright scenes the meter would darken, such as snow or a backlit subject, and minus for dark scenes or to protect bright highlights.

SceneSense suggests a compensation when the scene calls for it. It is a starting point: check the picture on the camera and adjust.

## Why SceneSense asks for your camera's reading {#meter-reading settings=SHUTTER_SPEED,METERING}

A phone picture can't measure the light the way your camera's meter can, because the phone adjusts its own exposure as it takes the picture. SceneSense therefore doesn't guess exact brightness from the photo. If you enter what your camera's meter suggests, it can turn that into exact settings; without it, it gives the principles and the limits instead.

## Checking the result {#checking-exposure settings=EXPOSURE_COMPENSATION challenges=HIGH_DYNAMIC_RANGE}

After the shot, the histogram shows the spread of tones from dark to bright. A graph piled against the right edge means highlights have turned pure white; against the left edge, shadows have turned pure black. Many cameras can also flash clipped highlights on the preview.

## A check without a meter {#sunny-16 settings=APERTURE,SHUTTER_SPEED,ISO}

An old rule of thumb, sunny 16, gives a sense of scale: in bright sun at f/16, a shutter speed of about one over the ISO gives a good exposure, such as 1/100 s at ISO 100. It is a rough check, not a replacement for the meter.
