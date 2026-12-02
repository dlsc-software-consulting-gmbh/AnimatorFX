package com.dlsc.animatorfx.editor.doc;

import com.dlsc.animatorfx.model.Vec2;

/**
 * Maths on 2D affine matrices in the layout of {@link com.dlsc.animatorfx.model.Transform#matrixAt}:
 * {@code {mxx, mxy, tx, myx, myy, ty}}.
 */
public final class Matrices {

    private Matrices() {
    }

    public static double[] identity() {
        return com.dlsc.animatorfx.automation.AffineMatrices.identity();
    }

    /**
     * The matrix that applies {@code b} first and {@code a} second.
     */
    public static double[] multiply(double[] a, double[] b) {
        return com.dlsc.animatorfx.automation.AffineMatrices.multiply(a, b);
    }

    /**
     * @return the inverse, or {@code null} when the matrix flattens the plane (a scale of zero)
     */
    public static double[] invert(double[] m) {
        return com.dlsc.animatorfx.automation.AffineMatrices.invert(m);
    }

    public static Vec2 apply(double[] m, Vec2 p) {
        return com.dlsc.animatorfx.automation.AffineMatrices.apply(m, p);
    }

    /**
     * Transforms a direction or a distance: the matrix without its translation.
     */
    public static Vec2 applyLinear(double[] m, Vec2 d) {
        return com.dlsc.animatorfx.automation.AffineMatrices.applyLinear(m, d);
    }

    public static boolean isIdentity(double[] m) {
        return com.dlsc.animatorfx.automation.AffineMatrices.isIdentity(m);
    }

    /**
     * Transform values that produce a matrix, see {@link #decompose}.
     */
    public record Decomposed(Vec2 position, Vec2 scale, double rotation, Vec2 skew) {
    }

    /**
     * Splits a matrix into the values of a {@link com.dlsc.animatorfx.model.Transform} with the
     * given anchor. The shear ends up in {@code skew.x}; {@code skew.y} is always 0 and
     * {@code scale.x} is never negative (a mirrored matrix has a negative {@code scale.y}).
     */
    public static Decomposed decompose(double[] m, Vec2 anchor) {
        var result = com.dlsc.animatorfx.automation.AffineMatrices.decompose(m, anchor);
        return new Decomposed(result.position(), result.scale(), result.rotation(), result.skew());
    }
}
