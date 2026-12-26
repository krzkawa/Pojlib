package pojlib.engine;

import android.content.Context;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;

import androidx.annotation.Keep;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import pojlib.util.Logger;

/**
 * Reads out what the game's narrator says, with the headset's text to speech.
 * The game uses the library Flite on Linux. Our libflite calls this class instead, on the narrator's thread.
 */
@Keep
public final class Narrator {
    private static final int START_TIMEOUT_SECONDS = 10;
    private static final int SPEECH_TIMEOUT_SECONDS = 60;

    private static final AtomicInteger lastId = new AtomicInteger();
    private static final Map<String, CountDownLatch> speaking = new ConcurrentHashMap<>();
    private static Context context;
    private static TextToSpeech engine;
    private static boolean failed;

    private Narrator() {}

    /** Lets the game's JVM find this class. The text to speech itself only starts when the narrator is used. */
    public static void prepare(Context context) {
        Narrator.context = context.getApplicationContext();
        System.loadLibrary("flite");
        register();
    }

    /** Says a text and returns when it was said, like Flite. Called by libflite. */
    static void speak(byte[] utf8, float volume) {
        TextToSpeech engine = start();
        if (engine == null) return;

        String text = new String(utf8, StandardCharsets.UTF_8);
        int maxLength = TextToSpeech.getMaxSpeechInputLength();
        if (text.length() > maxLength) text = text.substring(0, maxLength);

        String id = String.valueOf(lastId.incrementAndGet());
        CountDownLatch done = new CountDownLatch(1);
        speaking.put(id, done);
        try {
            Bundle parameters = new Bundle();
            parameters.putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, Math.max(0, Math.min(1, volume)));
            if (engine.speak(text, TextToSpeech.QUEUE_ADD, parameters, id) != TextToSpeech.SUCCESS) return;
            done.await(SPEECH_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            speaking.remove(id);
        }
    }

    private static synchronized TextToSpeech start() {
        if (engine != null || failed) return engine;

        CountDownLatch started = new CountDownLatch(1);
        int[] status = {TextToSpeech.ERROR};
        TextToSpeech created = new TextToSpeech(context, result -> {
            status[0] = result;
            started.countDown();
        });
        try {
            started.await(START_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        if (status[0] != TextToSpeech.SUCCESS) {
            Logger.getInstance().appendToLog("WARN! The narrator can't speak, the headset's text to speech didn't start");
            created.shutdown();
            failed = true;
            return null;
        }
        created.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override
            public void onStart(String id) {}

            @Override
            public void onDone(String id) {
                finish(id);
            }

            @Override
            public void onError(String id) {
                finish(id);
            }

            @Override
            public void onStop(String id, boolean interrupted) {
                finish(id);
            }
        });
        engine = created;
        return engine;
    }

    private static void finish(String id) {
        CountDownLatch done = speaking.get(id);
        if (done != null) done.countDown();
    }

    private static native void register();
}
