package studio.nexttake;

final class Orientation {
    // A camera SurfaceTexture can include a quarter turn in its sampling
    // matrix. Do not rotate that image a second time into the portrait viewport.
    static int remaining(float[] matrix,int sensorDegrees) {
        boolean swapped=Math.abs(matrix[1])>Math.abs(matrix[0]);
        if(swapped)return 0;
        return sensorDegrees==90 || sensorDegrees==270 ? sensorDegrees : 0;
    }
    static float unmirror(float[] matrix) {
        // The GL-to-buffer Y flip alone has negative determinant. A mirrored
        // camera stream has another reflection, making the determinant positive.
        return matrix[0]*matrix[5]-matrix[1]*matrix[4]>0 ? -1f : 1f;
    }
}
