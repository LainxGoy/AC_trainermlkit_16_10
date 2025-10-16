package com.example.trainermlkit;

import android.Manifest;
import android.content.Context;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.media.Image;
import android.os.Bundle;
import android.util.Log;
import android.widget.Button;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ExperimentalGetImage;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageProxy;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.common.util.concurrent.ListenableFuture;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.pose.Pose;
import com.google.mlkit.vision.pose.PoseDetector;
import com.google.mlkit.vision.pose.PoseDetection;
import com.google.mlkit.vision.pose.PoseLandmark;
import com.google.mlkit.vision.pose.defaults.PoseDetectorOptions;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@ExperimentalGetImage
public class MainActivity extends AppCompatActivity implements SensorEventListener {

    private static final String TAG = "TrainerMLKit";
    private static final int REQUEST_CAMERA_PERMISSION = 1001;

    private PreviewView previewView;
    private PoseOverlayView overlay;
    private TextView tvExercise, tvPushUpCount, tvSquatCount, tvJJCount;
    private Button btnToggle;
    private volatile boolean running = true;

    private ExecutorService cameraExecutor;
    private PoseDetector poseDetector;

    // Sensores
    private SensorManager sensorManager;
    private Sensor accelSensor;
    private float lastAccel = 0f;
    private long lastJumpTs = 0;

    // Contadores
    private int pushUpCounter = 0;
    private int squatCounter = 0;
    private int jjCounter = 0;

    // BroadcastReceiver
    private ScreenBroadcastReceiver screenReceiver;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        previewView = findViewById(R.id.previewView);
        overlay = findViewById(R.id.overlay);
        tvExercise = findViewById(R.id.tvExercise);
        tvPushUpCount = findViewById(R.id.tvPushUpCount);
        tvSquatCount = findViewById(R.id.tvSquatCount);

        btnToggle = findViewById(R.id.btnToggle);

        cameraExecutor = Executors.newSingleThreadExecutor();

        // Inicializar detector de pose
        PoseDetectorOptions options =
                new PoseDetectorOptions.Builder()
                        .setDetectorMode(PoseDetectorOptions.STREAM_MODE)
                        .build();
        poseDetector = PoseDetection.getClient(options);

        sensorManager = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        accelSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);

        btnToggle.setOnClickListener(v -> {
            running = !running;
            btnToggle.setText(running ? "Pausar" : "Reanudar");
        });

        screenReceiver = new ScreenBroadcastReceiver();
        registerReceiver(screenReceiver, new IntentFilter(android.content.Intent.ACTION_SCREEN_OFF));
        registerReceiver(screenReceiver, new IntentFilter(android.content.Intent.ACTION_SCREEN_ON));

        if (allPermissionsGranted()) startCamera();
        else ActivityCompat.requestPermissions(this,
                new String[]{Manifest.permission.CAMERA}, REQUEST_CAMERA_PERMISSION);
    }

    @Override
    protected void onResume() {
        super.onResume();
        sensorManager.registerListener(this, accelSensor, SensorManager.SENSOR_DELAY_UI);
    }

    @Override
    protected void onPause() {
        super.onPause();
        sensorManager.unregisterListener(this);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        cameraExecutor.shutdown();
        poseDetector.close();
        unregisterReceiver(screenReceiver);
    }

    private boolean allPermissionsGranted() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void startCamera() {
        ListenableFuture<ProcessCameraProvider> cameraProviderFuture =
                ProcessCameraProvider.getInstance(this);

        cameraProviderFuture.addListener(() -> {
            try {
                ProcessCameraProvider cameraProvider = cameraProviderFuture.get();

                Preview preview = new Preview.Builder().build();
                CameraSelector cameraSelector = CameraSelector.DEFAULT_FRONT_CAMERA;

                ImageAnalysis imageAnalysis =
                        new ImageAnalysis.Builder()
                                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                .build();

                imageAnalysis.setAnalyzer(cameraExecutor, imageProxy -> {
                    if (!running) {
                        imageProxy.close();
                        return;
                    }

                    Image mediaImage = imageProxy.getImage();
                    if (mediaImage != null) {
                        int rotationDegrees = imageProxy.getImageInfo().getRotationDegrees();
                        InputImage inputImage = InputImage.fromMediaImage(mediaImage, rotationDegrees);

                        poseDetector.process(inputImage)
                                .addOnSuccessListener(pose -> {
                                    String detected = classifyPose(pose);
                                    runOnUiThread(() -> {
                                        tvExercise.setText(detected);
                                        overlay.setPose(pose);

                                        // Actualizar contadores
                                        if ("FLEXIÓN (PUSH-UP)".equals(detected)) {
                                            pushUpCounter++;
                                            tvPushUpCount.setText("Push-ups: " + pushUpCounter);
                                        } else if ("SENTADILLA (SQUAT)".equals(detected)) {
                                            squatCounter++;
                                            tvSquatCount.setText("Squats: " + squatCounter);
                                        } else if ("JUMPING JACK".equals(detected)) {
                                            jjCounter++;
                                            tvJJCount.setText("Jumping Jacks: " + jjCounter);
                                        }
                                    });
                                    imageProxy.close();
                                })
                                .addOnFailureListener(e -> {
                                    Log.e(TAG, "Pose failed: " + e);
                                    imageProxy.close();
                                });
                    } else {
                        imageProxy.close();
                    }
                });

                preview.setSurfaceProvider(previewView.getSurfaceProvider());
                cameraProvider.unbindAll();
                cameraProvider.bindToLifecycle(this, cameraSelector, preview, imageAnalysis);

            } catch (Exception e) {
                Log.e(TAG, "Use case binding failed", e);
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private String classifyPose(Pose pose) {
        PoseLandmark leftHip = pose.getPoseLandmark(PoseLandmark.LEFT_HIP);
        PoseLandmark rightHip = pose.getPoseLandmark(PoseLandmark.RIGHT_HIP);
        PoseLandmark leftKnee = pose.getPoseLandmark(PoseLandmark.LEFT_KNEE);
        PoseLandmark rightKnee = pose.getPoseLandmark(PoseLandmark.RIGHT_KNEE);
        PoseLandmark leftShoulder = pose.getPoseLandmark(PoseLandmark.LEFT_SHOULDER);
        PoseLandmark rightShoulder = pose.getPoseLandmark(PoseLandmark.RIGHT_SHOULDER);
        PoseLandmark leftWrist = pose.getPoseLandmark(PoseLandmark.LEFT_WRIST);
        PoseLandmark rightWrist = pose.getPoseLandmark(PoseLandmark.RIGHT_WRIST);

        if (leftHip == null || rightHip == null || leftKnee == null || rightKnee == null
                || leftShoulder == null || rightShoulder == null) {
            return "Sin detección clara";
        }

        // Promedios
        float hipY = (leftHip.getPosition().y + rightHip.getPosition().y) / 2f;
        float kneeY = (leftKnee.getPosition().y + rightKnee.getPosition().y) / 2f;
        float shoulderY = (leftShoulder.getPosition().y + rightShoulder.getPosition().y) / 2f;
        float handsY = ((leftWrist != null ? leftWrist.getPosition().y : shoulderY)
                + (rightWrist != null ? rightWrist.getPosition().y : shoulderY)) / 2f;

        float hipToKnee = kneeY - hipY;
        float shoulderToHip = hipY - shoulderY;

        // Ratio relativo
        float hipKneeRatio = hipToKnee / shoulderToHip;
        float handShoulderRatio = (handsY - shoulderY) / shoulderToHip;

        // Heurísticas mejoradas
        boolean maybeSquat = hipKneeRatio < 0.8f && hipKneeRatio > 0.3f;
        boolean maybePushUp = handShoulderRatio > 0.5f && hipToKnee > 10;
        boolean maybeJJ = (leftWrist != null && rightWrist != null)
                && (leftWrist.getPosition().y < shoulderY - 0.5f * shoulderToHip
                && rightWrist.getPosition().y < shoulderY - 0.5f * shoulderToHip);

        boolean recentJump = (System.currentTimeMillis() - lastJumpTs) < 800;

        if (maybeJJ && recentJump) return "JUMPING JACK";
        if (maybePushUp) return "FLEXIÓN (PUSH-UP)";
        if (maybeSquat) return "SENTADILLA (SQUAT)";

        return "DESCONOCIDO";
    }


    @Override
    public void onSensorChanged(SensorEvent event) {
        if (event.sensor.getType() != Sensor.TYPE_ACCELEROMETER) return;

        float x = event.values[0];
        float y = event.values[1];
        float z = event.values[2];

        float accel = (float) Math.sqrt(x * x + y * y + z * z);
        float delta = Math.abs(accel - lastAccel);
        lastAccel = accel;

        if (delta > 10) lastJumpTs = System.currentTimeMillis();
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {}

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        if (requestCode == REQUEST_CAMERA_PERMISSION) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startCamera();
            }
        }
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
    }
}
