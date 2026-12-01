package io.github.kltyton.kltytonui.api.compat;

/**
 * Immutable world-space socket/locator transform aligned with ecosystem C04/C11 conventions:
 * Minecraft right-handed metric world coordinates (+Y up), normalized unit quaternion
 * {@code (rotX, rotY, rotZ, rotW)}, and metric scale.
 *
 * <p>Uses pure primitive fields so external adapters and headless tests have zero compile-time
 * coupling to Minecraft or JOML math types.</p>
 */
public record KuiSocketTransform(
        double posX,
        double posY,
        double posZ,
        float rotX,
        float rotY,
        float rotZ,
        float rotW,
        double scaleX,
        double scaleY,
        double scaleZ
) {
    public KuiSocketTransform {
        double lenSq = (double) rotX * rotX + (double) rotY * rotY + (double) rotZ * rotZ + (double) rotW * rotW;
        if (lenSq > 1.0e-12d && Double.isFinite(lenSq)) {
            float inv = (float) (1.0d / Math.sqrt(lenSq));
            rotX *= inv;
            rotY *= inv;
            rotZ *= inv;
            rotW *= inv;
        } else {
            rotX = 0.0f;
            rotY = 0.0f;
            rotZ = 0.0f;
            rotW = 1.0f;
        }
        if (!Double.isFinite(scaleX) || scaleX == 0.0d) scaleX = 1.0d;
        if (!Double.isFinite(scaleY) || scaleY == 0.0d) scaleY = 1.0d;
        if (!Double.isFinite(scaleZ) || scaleZ == 0.0d) scaleZ = 1.0d;
    }

    public static KuiSocketTransform of(double posX, double posY, double posZ,
                                        float rotX, float rotY, float rotZ, float rotW) {
        return new KuiSocketTransform(posX, posY, posZ, rotX, rotY, rotZ, rotW, 1.0d, 1.0d, 1.0d);
    }
}
