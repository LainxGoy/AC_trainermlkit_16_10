package com.example.trainermlkit;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

import com.google.mlkit.vision.pose.Pose;
import com.google.mlkit.vision.pose.PoseLandmark;

import java.util.List;

/**
 * Clase simple para dibujar los puntos del cuerpo detectados por ML Kit
 */
public class PoseOverlayView extends View {

    private Pose currentPose;
    private final Paint pointPaint;
    private final Paint linePaint;

    public PoseOverlayView(Context context) {
        this(context, null);
    }

    public PoseOverlayView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        pointPaint = new Paint();
        pointPaint.setColor(Color.GREEN);
        pointPaint.setStyle(Paint.Style.FILL);
        pointPaint.setStrokeWidth(8f);

        linePaint = new Paint();
        linePaint.setColor(Color.YELLOW);
        linePaint.setStrokeWidth(4f);
    }

    /** Actualiza la pose que se debe dibujar */
    public void setPose(Pose pose) {
        this.currentPose = pose;
        invalidate(); // redibuja la vista
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        if (currentPose == null) return;

        List<PoseLandmark> landmarks = currentPose.getAllPoseLandmarks();
        for (PoseLandmark landmark : landmarks) {
            canvas.drawCircle(
                    landmark.getPosition().x,
                    landmark.getPosition().y,
                    6f,
                    pointPaint
            );
        }

        // (opcional) Podés unir algunos puntos principales
        drawLine(canvas, PoseLandmark.LEFT_SHOULDER, PoseLandmark.RIGHT_SHOULDER);
        drawLine(canvas, PoseLandmark.LEFT_HIP, PoseLandmark.RIGHT_HIP);
        drawLine(canvas, PoseLandmark.LEFT_ELBOW, PoseLandmark.LEFT_WRIST);
        drawLine(canvas, PoseLandmark.RIGHT_ELBOW, PoseLandmark.RIGHT_WRIST);
        drawLine(canvas, PoseLandmark.LEFT_KNEE, PoseLandmark.LEFT_ANKLE);
        drawLine(canvas, PoseLandmark.RIGHT_KNEE, PoseLandmark.RIGHT_ANKLE);
    }

    private void drawLine(Canvas canvas, int startLandmarkType, int endLandmarkType) {
        if (currentPose == null) return;
        PoseLandmark start = currentPose.getPoseLandmark(startLandmarkType);
        PoseLandmark end = currentPose.getPoseLandmark(endLandmarkType);
        if (start != null && end != null) {
            canvas.drawLine(
                    start.getPosition().x,
                    start.getPosition().y,
                    end.getPosition().x,
                    end.getPosition().y,
                    linePaint
            );
        }
    }
}
