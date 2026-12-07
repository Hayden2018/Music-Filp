package com.haydern.musicflip.examples.main;

import android.content.res.Resources;
import android.opengl.Matrix;
import android.util.Log;

import com.google.mediapipe.formats.proto.LandmarkProto.NormalizedLandmark;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Scanner;

public class SVMDetector {

    private static final String TAG = "SVMDetector";
    private static final float EPSILON = 1e-6f;

    float[] transformMatrix = new float[16];
    private final float[] optMat = new float[16];
    private final float[] resultMat = new float[16];
    private final float[] tmpInput = new float[4];
    private final float[] tmpResult = new float[4];

    float blinkSensitivity = 0.5f;
    float nodSensitivity = 0.2f;

    // Params for blink detection
    float[] Np = new float[1434];
    float[] Rp = new float[1434];
    float[] Lp = new float[1434];
    float Nbias;
    float Rbias;
    float Lbias;

    public SVMDetector(Resources r) {
        Matrix.setIdentityM(transformMatrix, 0);
        try (InputStream stream = r.openRawResource(R.raw.blink_params);
             Scanner scanner = new Scanner(stream).useDelimiter("\\A")) {
            if (!scanner.hasNext()) {
                return;
            }
            String jsonString = scanner.next();
            JSONObject params = new JSONObject(jsonString);
            Nbias = (float) params.getDouble("N_bias");
            Rbias = (float) params.getDouble("R_bias");
            Lbias = (float) params.getDouble("L_bias");
            JSONArray Nparam = params.getJSONArray("N");
            JSONArray Rparam = params.getJSONArray("R");
            JSONArray Lparam = params.getJSONArray("L");
            for (int i = 0; i < 1434; ++i) {
                Np[i] = (float) Nparam.getDouble(i);
                Rp[i] = (float) Rparam.getDouble(i);
                Lp[i] = (float) Lparam.getDouble(i);
            }
        } catch (JSONException | IOException e) {
            Log.e(TAG, "Failed to load blink_params.json", e);
        }
    }

    public void setBlinkSensitivity(float s) {
        blinkSensitivity = s;
    }

    public void setNodSensitivity(float s) {
        nodSensitivity = s;
    }

    private static float clampUnit(float v) {
        return Math.max(-1.0f, Math.min(1.0f, v));
    }

    private float[] transform(NormalizedLandmark lm) {
        tmpInput[0] = lm.getX();
        tmpInput[1] = lm.getY();
        tmpInput[2] = lm.getZ();
        tmpInput[3] = 1.0f;

        Matrix.multiplyMV(tmpResult, 0, transformMatrix, 0, tmpInput, 0);
        return tmpResult;
    }

    public void setTransformMatrix(List<NormalizedLandmark> landmarks) {
        Matrix.setIdentityM(transformMatrix, 0);
        if (landmarks == null || landmarks.size() <= 323) {
            return;
        }

        // Base coordinate (Back-center of the face)
        float bx = (landmarks.get(93).getX() + landmarks.get(323).getX()) / 2f;
        float by = (landmarks.get(93).getY() + landmarks.get(323).getY()) / 2f;
        float bz = (landmarks.get(93).getZ() + landmarks.get(323).getZ()) / 2f;

        // Reference vector (Vector from base to nose)
        float rx = landmarks.get(1).getX() - bx;
        float ry = landmarks.get(1).getY() - by;
        float rz = landmarks.get(1).getZ() - bz;
        float norm = (float) Math.sqrt(rx * rx + ry * ry + rz * rz);
        if (norm < EPSILON) {
            return;
        }
        float scalar = 1.0f / norm;

        Matrix.setIdentityM(optMat, 0);
        Matrix.translateM(transformMatrix, 0, -bx, -by, -bz);
        Matrix.scaleM(optMat, 0, scalar, scalar, scalar);
        Matrix.multiplyMM(resultMat, 0, optMat, 0, transformMatrix, 0);
        System.arraycopy(resultMat, 0, transformMatrix, 0, 16);

        // Rotate reference vector to (0, 0, -1)
        float kx = -ry;
        float ky = rx;
        float kz = 0f;
        if (kx * kx + ky * ky > EPSILON * EPSILON) {
            float theta = (float) (Math.acos(clampUnit(-rz * scalar)) * 180.0 / Math.PI);
            Matrix.setIdentityM(optMat, 0);
            Matrix.rotateM(optMat, 0, theta, kx, ky, kz);
            Matrix.multiplyMM(resultMat, 0, optMat, 0, transformMatrix, 0);
            System.arraycopy(resultMat, 0, transformMatrix, 0, 16);
        }

        float[] top = transform(landmarks.get(10));

        // Up vector (Vector from base to face top)
        float ux = top[0];
        float uy = top[1];
        float uz = top[2];
        norm = (float) Math.sqrt(ux * ux + uy * uy + uz * uz);
        if (norm < EPSILON) {
            return;
        }
        scalar = 1.0f / norm;

        // Rotate up vector to (0, -1, 0)
        kx = uz;
        ky = 0f;
        kz = -ux;
        if (kx * kx + kz * kz > EPSILON * EPSILON) {
            float theta = (float) (Math.acos(clampUnit(-uy * scalar)) * 180.0 / Math.PI);
            Matrix.setIdentityM(optMat, 0);
            Matrix.rotateM(optMat, 0, theta, kx, ky, kz);
            Matrix.multiplyMM(resultMat, 0, optMat, 0, transformMatrix, 0);
            System.arraycopy(resultMat, 0, transformMatrix, 0, 16);
        }
    }

    public Enum<MainActivity.Blink> detectBlink(List<NormalizedLandmark> landmarks) {
        if (landmarks == null || landmarks.size() < 478) {
            return MainActivity.Blink.NONE;
        }

        float Nscore = -Nbias + (0.9f - blinkSensitivity * 1.2f);
        float Rscore = -Rbias;
        float Lscore = -Lbias;

        for (int i = 0; i < 1434; i = i + 3) {
            float[] lm = transform(landmarks.get(i / 3));
            Nscore += Np[i] * lm[0] + Np[i + 1] * lm[1] + Np[i + 2] * lm[2];
            Rscore += Rp[i] * lm[0] + Rp[i + 1] * lm[1] + Rp[i + 2] * lm[2];
            Lscore += Lp[i] * lm[0] + Lp[i + 1] * lm[1] + Lp[i + 2] * lm[2];
        }

        if (Nscore > Rscore && Nscore > Lscore) {
            return MainActivity.Blink.NONE;
        }
        if (Rscore > Lscore) {
            return MainActivity.Blink.LEFT;
        }
        return MainActivity.Blink.RIGHT;
    }

    public Enum<MainActivity.Shake> detectShake(List<NormalizedLandmark> landmarks) {
        if (landmarks == null || landmarks.size() <= 323) {
            return MainActivity.Shake.NONE;
        }

        // Base coordinate (Back-center of the face)
        float bx = (landmarks.get(93).getX() + landmarks.get(323).getX()) / 2f;
        float bz = (landmarks.get(93).getZ() + landmarks.get(323).getZ()) / 2f;

        // Reference vector (Vector from base to nose)
        float rx = landmarks.get(1).getX() - bx;
        float rz = landmarks.get(1).getZ() - bz;
        if (Math.abs(rz) < EPSILON) {
            return MainActivity.Shake.NONE;
        }

        float ratio = rx / rz;
        if (ratio > 0.2f) return MainActivity.Shake.RIGHT;
        if (ratio < -0.2f) return MainActivity.Shake.LEFT;
        return MainActivity.Shake.NONE;
    }

    public Enum<MainActivity.Nod> detectNod(List<NormalizedLandmark> landmarks) {
        if (landmarks == null || landmarks.size() <= 323) {
            return MainActivity.Nod.NONE;
        }

        // Base coordinate (Back-center of the face)
        float by = (landmarks.get(93).getY() + landmarks.get(323).getY()) / 2f;
        float bz = (landmarks.get(93).getZ() + landmarks.get(323).getZ()) / 2f;

        // Reference vector (Vector from base to nose)
        float ry = landmarks.get(1).getY() - by;
        float rz = landmarks.get(1).getZ() - bz;
        if (Math.abs(rz) < EPSILON) {
            return MainActivity.Nod.NONE;
        }

        float threshold = 0.4f - nodSensitivity;
        float ratio = ry / rz;

        if (ratio > threshold) return MainActivity.Nod.UP;
        if (ratio < -threshold) return MainActivity.Nod.DOWN;
        return MainActivity.Nod.NONE;
    }
}
