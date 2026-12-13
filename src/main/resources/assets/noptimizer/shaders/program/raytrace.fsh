#version 150

uniform sampler2D DiffuseSampler;
uniform sampler2D DiffuseDepthSampler;
uniform vec2 OutSize;

in vec2 texCoord;

out vec4 fragColor;

const float NEAR = 0.05;
const float FAR = 1000.0;

float getLinearDepth(vec2 uv) {
    float z = texture(DiffuseDepthSampler, uv).r;
    float ndc = clamp(z * 2.0 - 1.0, -1.0, 1.0);
    float denom = (FAR + NEAR) - ndc * (FAR - NEAR);
    if (denom <= 0.0001) return FAR;
    return (2.0 * NEAR * FAR) / denom;
}

vec3 getViewPos(vec2 uv) {
    float depth = getLinearDepth(uv);
    vec2 ndc = uv * 2.0 - 1.0;
    float aspect = OutSize.x / max(1.0, OutSize.y);
    vec3 ray = vec3(ndc.x * aspect * 0.7, ndc.y * 0.7, -1.0);
    return ray * depth;
}

vec3 safeNormalize(vec3 v, vec3 fallback) {
    float lenSq = dot(v, v);
    if (lenSq < 0.000001 || isnan(lenSq) || isinf(lenSq)) {
        return fallback;
    }
    return v * inversesqrt(lenSq);
}

vec3 getNormal(vec3 pos) {
    vec3 dx = dFdx(pos);
    vec3 dy = dFdy(pos);
    vec3 n = cross(dx, dy);
    return safeNormalize(n, vec3(0.0, 1.0, 0.0));
}

float hash(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

void main() {
    vec4 baseColor = texture(DiffuseSampler, texCoord);
    float rawDepth = texture(DiffuseDepthSampler, texCoord).r;

    // -------------------------------------------------------------
    // 0. Locate Primary Celestial Light Source (Sun / Moon) in Screen Space
    // -------------------------------------------------------------
    vec2 sunUV = vec2(0.5, 0.20);
    float maxSkyLuma = 0.0;
    vec3 dominantSunColor = vec3(1.0, 0.90, 0.75);

    // 15-tap fast sky scan to track celestial light source
    for (int sy = 0; sy < 3; sy++) {
        for (int sx = 0; sx < 5; sx++) {
            vec2 testUV = vec2(0.10 + float(sx) * 0.20, 0.05 + float(sy) * 0.18);
            float testD = texture(DiffuseDepthSampler, testUV).r;
            if (testD >= 0.999) {
                vec3 skyRgb = texture(DiffuseSampler, testUV).rgb;
                float luma = dot(skyRgb, vec3(0.299, 0.587, 0.114));
                if (luma > maxSkyLuma) {
                    maxSkyLuma = luma;
                    sunUV = testUV;
                    dominantSunColor = skyRgb;
                }
            }
        }
    }

    // -------------------------------------------------------------
    // 1. Volumetric God Rays (Crepuscular Sunlight Beams)
    // -------------------------------------------------------------
    vec3 godRays = vec3(0.0);
    if (maxSkyLuma > 0.40) {
        vec2 rayDelta = (sunUV - texCoord);
        float rayDist = length(rayDelta);
        vec2 stepUV = (rayDelta / max(0.001, rayDist)) * min(rayDist, 0.35) / 12.0;

        vec2 marchUV = texCoord;
        float rayPassed = 0.0;

        for (int r = 0; r < 12; r++) {
            marchUV += stepUV;
            float sampleD = texture(DiffuseDepthSampler, clamp(marchUV, 0.0, 1.0)).r;
            if (sampleD >= 0.999) {
                rayPassed += 1.0;
            }
        }
        rayPassed /= 12.0;

        float sunProximity = clamp(1.0 - rayDist * 1.3, 0.0, 1.0);
        vec3 beamColor = mix(vec3(1.0, 0.85, 0.60), dominantSunColor, 0.50);
        godRays = beamColor * rayPassed * sunProximity * 0.38;
    }

    // -------------------------------------------------------------
    // Sky & Far Background: Pass through with God Rays & Solid Alpha 1.0
    // -------------------------------------------------------------
    if (rawDepth >= 0.9992) {
        vec3 skyComposite = baseColor.rgb + godRays;
        // Soft optical bloom on direct sun
        float skyLuma = dot(baseColor.rgb, vec3(0.2126, 0.7152, 0.0722));
        if (skyLuma > 0.90) {
            skyComposite += baseColor.rgb * (skyLuma - 0.90) * 0.40;
        }
        fragColor = vec4(clamp(skyComposite, 0.0, 1.0), 1.0);
        return;
    }

    vec3 viewPos = getViewPos(texCoord);
    float viewDist = -viewPos.z;

    // Distant background beyond 64 blocks: clean rendering with god rays
    if (viewDist > 64.0) {
        vec3 distantComposite = baseColor.rgb + godRays * 0.50;
        fragColor = vec4(clamp(distantComposite, 0.0, 1.0), 1.0);
        return;
    }

    vec3 normal = getNormal(viewPos);

    // -------------------------------------------------------------
    // 2. Ray-Traced Ambient Occlusion (SSAO Contact Shadows)
    // -------------------------------------------------------------
    float occlusion = 0.0;
    float aoRadius = 0.50; // 50 cm contact shadow radius
    float randomAngle = hash(texCoord * OutSize) * 6.2831853;
    mat2 rotMat = mat2(cos(randomAngle), -sin(randomAngle), sin(randomAngle), cos(randomAngle));

    const vec2 kernel[8] = vec2[8](
        vec2(0.50, 0.00), vec2(-0.50, 0.00), vec2(0.00, 0.50), vec2(0.00, -0.50),
        vec2(0.35, 0.35), vec2(-0.35, 0.35), vec2(0.35, -0.35), vec2(-0.35, -0.35)
    );

    float aoDistFade = clamp(1.0 - (viewDist - 16.0) / 32.0, 0.0, 1.0);

    if (aoDistFade > 0.01) {
        for (int i = 0; i < 8; i++) {
            vec2 offsetUV = rotMat * kernel[i] * (aoRadius / max(1.0, viewDist));
            vec2 sampleUV = clamp(texCoord + offsetUV, 0.001, 0.999);

            float sRawDepth = texture(DiffuseDepthSampler, sampleUV).r;
            if (sRawDepth >= 0.9992) continue;

            vec3 samplePos = getViewPos(sampleUV);
            vec3 diff = samplePos - viewPos;
            float dist = length(diff);

            if (dist > 0.02 && dist < aoRadius) {
                vec3 dir = diff / dist;
                float angleWeight = max(0.0, dot(normal, dir));
                float rangeFade = 1.0 - (dist / aoRadius);
                occlusion += angleWeight * rangeFade;
            }
        }
    }

    float rawAo = 1.0 - (occlusion / 8.0) * 1.6;
    float aoFactor = mix(1.0, clamp(rawAo, 0.35, 1.0), aoDistFade);

    // -------------------------------------------------------------
    // 3. Ray-Traced Global Illumination (Colored Ambient Bounce)
    // -------------------------------------------------------------
    vec3 giBounceColor = vec3(0.0);
    float giTotalWeight = 0.0;

    const vec2 giOffsets[6] = vec2[6](
        vec2( 0.025,  0.015),
        vec2(-0.025,  0.015),
        vec2( 0.015, -0.025),
        vec2(-0.015, -0.025),
        vec2( 0.035,  0.000),
        vec2(-0.035,  0.000)
    );

    for (int g = 0; g < 6; g++) {
        vec2 giUV = clamp(texCoord + giOffsets[g], 0.01, 0.99);
        float giRawD = texture(DiffuseDepthSampler, giUV).r;
        if (giRawD >= 0.9992) continue;

        vec3 giSamplePos = getViewPos(giUV);
        vec3 giDiff = giSamplePos - viewPos;
        float giDist = length(giDiff);

        if (giDist > 0.10 && giDist < 2.50) {
            vec3 giNormal = getNormal(giSamplePos);
            // Neighboring surface receiving sky/sunlight
            if (giNormal.y > 0.35) {
                vec3 neighborColor = texture(DiffuseSampler, giUV).rgb;
                float transfer = max(0.0, dot(normal, -giDiff / giDist));
                giBounceColor += neighborColor * transfer;
                giTotalWeight += transfer;
            }
        }
    }

    vec3 giContribution = vec3(0.0);
    if (giTotalWeight > 0.01) {
        giContribution = (giBounceColor / giTotalWeight) * 0.22 * aoDistFade;
    }

    // -------------------------------------------------------------
    // 4. Screen-Space Ray-Marched Reflections (SSR) + Specular Sun Glint
    // -------------------------------------------------------------
    vec3 reflectionColor = vec3(0.0);
    float reflectionHit = 0.0;
    float sunSpecularGlint = 0.0;

    bool isWater = (baseColor.b > baseColor.r * 1.15 && baseColor.b > 0.20);
    bool isIce = (baseColor.b > 0.55 && baseColor.g > 0.55 && baseColor.r > 0.45);
    bool isReflectiveSurface = (isWater || isIce) && (normal.y > 0.60);

    float fresnel = 0.0;
    if (isReflectiveSurface) {
        vec3 viewDir = safeNormalize(viewPos, vec3(0.0, 0.0, -1.0));
        vec3 reflectDir = reflect(viewDir, normal);

        // Specular sun reflection glint across water/ice
        if (maxSkyLuma > 0.40) {
            vec2 toSun = normalize(sunUV - texCoord);
            vec2 reflect2D = normalize(reflectDir.xy + vec2(0.0, 0.001));
            float glintAlign = max(0.0, dot(reflect2D, toSun));
            sunSpecularGlint = pow(glintAlign, 18.0) * (isWater ? 1.4 : 0.7);
        }

        // March 16 ray steps in view space
        vec3 marchRay = viewPos;
        vec3 stepVec = reflectDir * 0.45;

        for (int step = 0; step < 16; step++) {
            marchRay += stepVec;

            if (-marchRay.z <= 0.1) break;

            float aspect = OutSize.x / max(1.0, OutSize.y);
            vec2 projUV = vec2(
                (marchRay.x / (-marchRay.z * aspect * 0.7)) * 0.5 + 0.5,
                (marchRay.y / (-marchRay.z * 0.7)) * 0.5 + 0.5
            );

            if (projUV.x < 0.01 || projUV.x > 0.99 || projUV.y < 0.01 || projUV.y > 0.99) {
                break;
            }

            float sampleDepth = getLinearDepth(projUV);
            float rayDepth = -marchRay.z;
            float depthDiff = rayDepth - sampleDepth;

            if (depthDiff >= 0.0 && depthDiff < 1.0) {
                reflectionColor = texture(DiffuseSampler, projUV).rgb;
                reflectionHit = 1.0;
                break;
            }
        }

        // Fresnel reflection curve
        fresnel = 0.06 + 0.68 * pow(clamp(1.0 - dot(-viewDir, normal), 0.0, 1.0), 3.0);
    }

    // -------------------------------------------------------------
    // 5. Composite, Volumetrics, Bloom & ACES Filmic Tone Mapping
    // -------------------------------------------------------------
    // Base lighting with SSAO contact shadows & GI bounce
    vec3 shadedColor = (baseColor.rgb * aoFactor) + giContribution;

    // Apply SSR reflections
    if (reflectionHit > 0.0) {
        shadedColor = mix(shadedColor, reflectionColor, fresnel * 0.78);
    }

    // Apply specular sun glint on water/ice
    shadedColor += dominantSunColor * sunSpecularGlint;

    // Add volumetric god rays
    shadedColor += godRays;

    // Optical emissive bloom on light sources (torches, lava, glowing blocks)
    float luma = dot(baseColor.rgb, vec3(0.2126, 0.7152, 0.0722));
    if (luma > 0.82) {
        float bloomFactor = (luma - 0.82) * 1.8;
        shadedColor += baseColor.rgb * bloomFactor * 0.30;
    }

    // ACES-inspired filmic tone curve for rich contrast and vibrant cinematic color
    vec3 x = max(vec3(0.0), shadedColor);
    vec3 toneMapped = (x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14);
    shadedColor = clamp(toneMapped, 0.0, 1.0);

    // Natural vibrance boost (+12%)
    float finalLuma = dot(shadedColor, vec3(0.2126, 0.7152, 0.0722));
    shadedColor = mix(vec3(finalLuma), shadedColor, 1.12);

    // Guaranteed NaN / Inf safeguard (failsafe to original color)
    if (isnan(shadedColor.r) || isnan(shadedColor.g) || isnan(shadedColor.b) ||
        isinf(shadedColor.r) || isinf(shadedColor.g) || isinf(shadedColor.b)) {
        shadedColor = baseColor.rgb;
    }

    // Output with solid opaque alpha = 1.0 to prevent window blit blackouts
    fragColor = vec4(clamp(shadedColor, 0.0, 1.0), 1.0);
}
