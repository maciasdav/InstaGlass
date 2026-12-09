/*
 * AGSL shaders taken from Kyant0/backdrop v2.0.0
 * (backdrop/src/.../internal/Shaders.kt).
 * https://github.com/Kyant0/backdrop — Copyright 2025 Kyant, Apache License 2.0
 *
 * Changes: comments, and the lens band is capped at half the shape (see
 * the comment in the shaders).
 */
package io.github.maciasdav.instaglass.glass

internal object Shaders {

    /**
     * Signed distance functions (SDF) of a rounded rectangle. Negative
     * inside the shape, zero on the edge, positive outside.
     */
    private const val ROUNDED_RECT_SDF = """
// Corner radius of the quadrant `coord` falls in.
// radii = (top-left, top-right, bottom-right, bottom-left).
float radiusAt(float2 coord, float4 radii) {
    if (coord.x >= 0.0) {
        if (coord.y <= 0.0) return radii.y;
        else return radii.z;
    } else {
        if (coord.y <= 0.0) return radii.x;
        else return radii.w;
    }
}

// Distance from `coord` (centered) to the shape's edge.
float sdRoundedRect(float2 coord, float2 halfSize, float radius) {
    float2 cornerCoord = abs(coord) - (halfSize - float2(radius));
    float outside = length(max(cornerCoord, 0.0)) - radius;
    float inside = min(max(cornerCoord.x, cornerCoord.y), 0.0);
    return outside + inside;
}

// Outward direction of the nearest edge (the surface "normal").
float2 gradSdRoundedRect(float2 coord, float2 halfSize, float radius) {
    float2 cornerCoord = abs(coord) - (halfSize - float2(radius));
    if (cornerCoord.x >= 0.0 || cornerCoord.y >= 0.0) {
        return sign(coord) * normalize(max(cornerCoord, 0.0));
    } else {
        float gradX = step(cornerCoord.y, cornerCoord.x);
        return sign(coord) * float2(gradX, 1.0 - gradX);
    }
}"""

    /**
     * Lens: within the `refractionHeight` band along the edge, shifts the
     * sampled point along a circular profile, like the rounded edge of thick
     * glass. The center shows undistorted.
     *
     * Uniforms:
     *  - content           the image to refract (the captured backdrop)
     *  - size              shape size in px
     *  - offset            offset if the capture has a margin (0 here)
     *  - cornerRadii       radii of the 4 corners
     *  - refractionHeight  width of the bent band
     *  - refractionAmount  maximum shift (negative = inwards)
     *  - depthEffect       0/1, adds radial curvature
     */
    const val REFRACTION = """
uniform shader content;

uniform float2 size;
uniform float2 offset;
uniform float4 cornerRadii;
uniform float refractionHeight;
uniform float refractionAmount;
uniform float depthEffect;

$ROUNDED_RECT_SDF

// Quarter-circle profile: 0 at the lens center, 1 at the edge.
float circleMap(float x) {
    return 1.0 - sqrt(1.0 - x * x);
}

half4 main(float2 coord) {
    float2 halfSize = size * 0.5;
    float2 centeredCoord = (coord + offset) - halfSize;
    float radius = radiusAt(coord, cornerRadii);

    float sd = sdRoundedRect(centeredCoord, halfSize, radius);
    // The lens band can't go past half the shape: if the top and bottom bands
    // meet, the shift flips direction at the center line and a line shows
    // along the capsule (issue #1).
    float lensHeight = min(refractionHeight, min(halfSize.x, halfSize.y));
    // Away from the edge: flat glass, no distortion.
    if (-sd >= lensHeight) {
        return content.eval(coord);
    }
    sd = min(sd, 0.0);

    float d = circleMap(1.0 - -sd / lensHeight) * refractionAmount;
    float gradRadius = min(radius * 1.5, min(halfSize.x, halfSize.y));
    float2 grad = normalize(gradSdRoundedRect(centeredCoord, halfSize, gradRadius) + depthEffect * normalize(centeredCoord));

    float2 refractedCoord = coord + d * grad;
    return content.eval(refractedCoord);
}"""

    /**
     * The same lens with chromatic dispersion: samples seven times along the
     * normal (red → violet) and recombines the color. The split grows at the
     * corners (x·y product) and is zero on the axes.
     *
     * Extra uniform:
     *  - chromaticAberration  dispersion strength (0..1)
     */
    const val REFRACTION_DISPERSION = """
uniform shader content;

uniform float2 size;
uniform float2 offset;
uniform float4 cornerRadii;
uniform float refractionHeight;
uniform float refractionAmount;
uniform float depthEffect;
uniform float chromaticAberration;

$ROUNDED_RECT_SDF

float circleMap(float x) {
    return 1.0 - sqrt(1.0 - x * x);
}

half4 main(float2 coord) {
    float2 halfSize = size * 0.5;
    float2 centeredCoord = (coord + offset) - halfSize;
    float radius = radiusAt(coord, cornerRadii);

    float sd = sdRoundedRect(centeredCoord, halfSize, radius);
    // The lens band can't go past half the shape: if the top and bottom bands
    // meet, the shift flips direction at the center line and a line shows
    // along the capsule (issue #1).
    float lensHeight = min(refractionHeight, min(halfSize.x, halfSize.y));
    if (-sd >= lensHeight) {
        return content.eval(coord);
    }
    sd = min(sd, 0.0);

    float d = circleMap(1.0 - -sd / lensHeight) * refractionAmount;
    float gradRadius = min(radius * 1.5, min(halfSize.x, halfSize.y));
    float2 grad = normalize(gradSdRoundedRect(centeredCoord, halfSize, gradRadius) + depthEffect * normalize(centeredCoord));

    float2 refractedCoord = coord + d * grad;
    float dispersionIntensity = chromaticAberration * ((centeredCoord.x * centeredCoord.y) / (halfSize.x * halfSize.y));
    float2 dispersedCoord = d * grad * dispersionIntensity;

    // Seven shifted samples; each one feeds the channels of its color.
    half4 color = half4(0.0);

    half4 red = content.eval(refractedCoord + dispersedCoord);
    color.r += red.r / 3.5;
    color.a += red.a / 7.0;

    half4 orange = content.eval(refractedCoord + dispersedCoord * (2.0 / 3.0));
    color.r += orange.r / 3.5;
    color.g += orange.g / 7.0;
    color.a += orange.a / 7.0;

    half4 yellow = content.eval(refractedCoord + dispersedCoord * (1.0 / 3.0));
    color.r += yellow.r / 3.5;
    color.g += yellow.g / 3.5;
    color.a += yellow.a / 7.0;

    half4 green = content.eval(refractedCoord);
    color.g += green.g / 3.5;
    color.a += green.a / 7.0;

    half4 cyan = content.eval(refractedCoord - dispersedCoord * (1.0 / 3.0));
    color.g += cyan.g / 3.5;
    color.b += cyan.b / 3.0;
    color.a += cyan.a / 7.0;

    half4 blue = content.eval(refractedCoord - dispersedCoord * (2.0 / 3.0));
    color.b += blue.b / 3.0;
    color.a += blue.a / 7.0;

    half4 purple = content.eval(refractedCoord - dispersedCoord);
    color.r += purple.r / 7.0;
    color.b += purple.b / 3.0;
    color.a += purple.a / 7.0;

    return color;
}"""

    /**
     * Specular rim highlight: intensity from how much the edge normal faces
     * the light (`angle`). It's painted as a thin stroke with PLUS blending,
     * so it lights up what's below instead of covering it. It shines on both
     * opposite sides along the light's axis.
     *
     * Uniforms: size, cornerRadii, color (of the highlight), angle (radians), falloff.
     */
    const val HIGHLIGHT = """
uniform float2 size;
uniform float4 cornerRadii;
layout(color) uniform half4 color;
uniform float angle;
uniform float falloff;

$ROUNDED_RECT_SDF

half4 main(float2 coord) {
    float2 halfSize = size * 0.5;
    float2 centeredCoord = coord - halfSize;
    float radius = radiusAt(coord, cornerRadii);

    float gradRadius = min(radius * 1.5, min(halfSize.x, halfSize.y));
    float2 grad = gradSdRoundedRect(centeredCoord, halfSize, gradRadius);
    float2 normal = float2(cos(angle), sin(angle));
    float d = dot(grad, normal);
    float intensity = pow(abs(d), falloff);
    return color * intensity;
}"""
}
