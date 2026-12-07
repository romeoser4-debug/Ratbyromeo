package com.sys.sync;

import android.content.Context;
import android.graphics.ImageFormat;
import android.hardware.camera2.*;
import android.media.Image;
import android.media.ImageReader;
import android.os.Handler;
import android.os.HandlerThread;
import java.nio.ByteBuffer;

public class CamCapture {
    public interface Cb { void ok(byte[] jpeg); void err(String e); }
    
    public static void capture(Context ctx, boolean front, Cb cb) {
        try {
            CameraManager cm = (CameraManager) ctx.getSystemService(Context.CAMERA_SERVICE);
            String camId = null;
            for (String id : cm.getCameraIdList()) {
                CameraCharacteristics cc = cm.getCameraCharacteristics(id);
                Integer face = cc.get(CameraCharacteristics.LENS_FACING);
                if (face != null && face == (front ? CameraCharacteristics.LENS_FACING_FRONT : CameraCharacteristics.LENS_FACING_BACK)) { 
                    camId = id; 
                    break; 
                }
            }
            if (camId == null) { cb.err("No camera found"); return; }

            HandlerThread ht = new HandlerThread("cam"); ht.start(); Handler h = new Handler(ht.getLooper());
            ImageReader reader = ImageReader.newInstance(1280, 720, ImageFormat.JPEG, 1);
            
            reader.setOnImageAvailableListener(r -> {
                try (Image img = r.acquireLatestImage()) {
                    if (img == null) { cb.err("null image"); return; }
                    ByteBuffer buf = img.getPlanes()[0].getBuffer(); 
                    byte[] data = new byte[buf.remaining()]; 
                    buf.get(data); 
                    cb.ok(data);
                } catch (Exception e) { cb.err(e.getMessage()); }
                r.close(); ht.quitSafely();
            }, h);

            CameraCaptureSession.StateCallback ss = new CameraCaptureSession.StateCallback() {
                @Override public void onConfigured(CameraCaptureSession s) { 
                    try { 
                        CaptureRequest.Builder b = s.getDevice().createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE); 
                        b.addTarget(reader.getSurface()); 
                        s.capture(b.build(), null, h); 
                    } catch (Exception e) { cb.err(e.getMessage()); } 
                }
                @Override public void onConfigureFailed(CameraCaptureSession s) { cb.err("Config fail"); }
            };

            CameraDevice.StateCallback ds = new CameraDevice.StateCallback() {
                @Override public void onOpened(CameraDevice d) { 
                    try { 
                        d.createCaptureSession(java.util.Collections.singletonList(reader.getSurface()), ss, h); 
                    } catch (Exception e) { cb.err(e.getMessage()); } 
                }
                @Override public void onDisconnected(CameraDevice d) { d.close(); }
                @Override public void onError(CameraDevice d, int e) { cb.err("Camera err " + e); }
            };
            
            cm.openCamera(camId, ds, h);
        } catch (Exception e) { cb.err(e.getMessage()); }
    }
}
