package com.example.quicktrans;

import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.mlkit.common.model.DownloadConditions;
import com.google.mlkit.nl.translate.TranslateLanguage;
import com.google.mlkit.nl.translate.Translation;
import com.google.mlkit.nl.translate.Translator;
import com.google.mlkit.nl.translate.TranslatorOptions;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;

import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;

import java.util.Locale;
import java.util.UUID;
public class MainActivity extends AppCompatActivity {

    private static final String TAG = "QuickTrans";

    private Translator translator; // Keep as a field so we can close() it.

    private TextToSpeech tts;
    private boolean ttsReady = false;

    // If translate finishes before TTS init completes, we queue the last phrase to speak.
    private String pendingSourceToSpeak = null;
    private String sourceLangCode;
    private String targetLangCode;

    private void finishNoAnim() {
        finish();
        overridePendingTransition(0, 0);
    }

    // Standardize the name at the top of your class to avoid typos
    private static final String PREFS_NAME = "QuickTransPrefs";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        overridePendingTransition(0, 0);

        // FIX 1: Use the correct file name "QuickTransPrefs"
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        sourceLangCode = prefs.getString("src_lang", "fr");
        targetLangCode = prefs.getString("tar_lang", "en");

        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                // FIX 2: Use the Mapper to set the initial voice
                Locale ttsLocale = LanguageMapper.getLocaleFromCode(sourceLangCode);
                int langRes = tts.setLanguage(ttsLocale);

                ttsReady = (langRes != TextToSpeech.LANG_MISSING_DATA && langRes != TextToSpeech.LANG_NOT_SUPPORTED);

                tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                    @Override public void onStart(String utteranceId) { }
                    @Override public void onError(String utteranceId) { runOnUiThread(() -> finishNoAnim()); }
                    @Override public void onDone(String utteranceId) { runOnUiThread(() -> finishNoAnim()); }
                });

                if (ttsReady && pendingSourceToSpeak != null) {
                    speakAndClose(pendingSourceToSpeak);
                    pendingSourceToSpeak = null;
                }
            }
        });

        handleIntent(getIntent(), "onCreate");
    }

    private void translateAndToast(String textToTranslate) {
        if (translator == null) {
            // 3. Dynamic Translator Options
            TranslatorOptions options = new TranslatorOptions.Builder()
                    .setSourceLanguage(sourceLangCode)
                    .setTargetLanguage(targetLangCode)
                    .build();
            translator = Translation.getClient(options);
        }

        DownloadConditions conditions = new DownloadConditions.Builder().build();

        translator.downloadModelIfNeeded(conditions)
                .continueWithTask(task -> {
                    if (!task.isSuccessful()) throw task.getException();
                    return translator.translate(textToTranslate);
                })
                .addOnSuccessListener(translatedText -> {
                    String msg = textToTranslate + " -> " + translatedText;
                    Toast.makeText(this, msg, Toast.LENGTH_LONG).show();

                    if (ttsReady) {
                        speakAndClose(textToTranslate);
                    } else {
                        pendingSourceToSpeak = textToTranslate;
                    }
                })
                .addOnFailureListener(e -> {
                    Toast.makeText(this, "Translation failed", Toast.LENGTH_SHORT).show();
                    finishNoAnim();
                });
    }

    private void speakAndClose(String text) {
        if (tts == null || !ttsReady) {
            finishNoAnim();
            return;
        }
        String utteranceId = UUID.randomUUID().toString();
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        overridePendingTransition(0, 0);
        setIntent(intent);

        // FIX 3: Stop any old speech before starting new one
        if (tts != null) tts.stop();

        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        String newSrc = prefs.getString("src_lang", "fr");
        String newTar = prefs.getString("tar_lang", "en");

        // FIX 4: Update the Translator AND the TTS Voice
        if (!newSrc.equals(sourceLangCode) || !newTar.equals(targetLangCode)) {
            sourceLangCode = newSrc;
            targetLangCode = newTar;

            if (translator != null) {
                translator.close();
                translator = null;
            }

            // Update TTS voice to the new source language
            if (ttsReady && tts != null) {
                tts.setLanguage(LanguageMapper.getLocaleFromCode(sourceLangCode));
            }
        }

        handleIntent(intent, "onNewIntent");
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (translator != null) {
            translator.close();
            translator = null;
        }
        if (tts != null) {
            tts.stop();
            tts.shutdown();
            tts = null;
        }
    }

    private void handleIntent(Intent inIntent, String where) {
        if (inIntent == null) {
            finishNoAnim();
            return;
        }

        String action = inIntent.getAction();
        Uri data = inIntent.getData();

        String incoming = "";

        if (Intent.ACTION_VIEW.equals(action)) {
            // quicktrans://translate?text=...
            if (data != null) {
                String qText = data.getQueryParameter("text");
                if (qText != null) incoming = qText;
            }
        } else if (Intent.ACTION_PROCESS_TEXT.equals(action)) {
            CharSequence cs = inIntent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT);
            if (cs != null) incoming = cs.toString();
        } else if (Intent.ACTION_SEND.equals(action)) {
            String s = inIntent.getStringExtra(Intent.EXTRA_TEXT);
            if (s != null) incoming = s;
        } else {
            finishNoAnim();
            return;
        }

        incoming = decodeAndTrim(incoming);
        if (incoming.isEmpty()) {
            finishNoAnim();
            return;
        }

        Log.i(TAG, "[" + where + "] action=" + action + " text=«" + incoming + "»");

        // translateFrToEnAndToast(incoming);
        translateAndToast(incoming);
    }

    private String decodeAndTrim(String s) {
        if (s == null) return "";
        try {
            return URLDecoder.decode(s, StandardCharsets.UTF_8.name()).trim();
        } catch (Exception ignored) {
            return s.trim();
        }
    }
    /*
    private void translateFrToEnAndToast(String frenchText) {
        // Build translator (FR -> EN) lazily
        if (translator == null) {
            TranslatorOptions options =
                    new TranslatorOptions.Builder()
                            .setSourceLanguage(TranslateLanguage.FRENCH)
                            .setTargetLanguage(TranslateLanguage.ENGLISH)
                            .build();
            translator = Translation.getClient(options);
        }

        DownloadConditions conditions = new DownloadConditions.Builder()
                // .requireWifi()  // optional: only download over Wi-Fi
                .build();

        // Ensure model is available, then translate
        translator.downloadModelIfNeeded(conditions)
                .continueWithTask(task -> {
                    if (!task.isSuccessful()) {
                        throw task.getException();
                    }
                    return translator.translate(frenchText);
                })
                .addOnSuccessListener(english -> {
                    String msg = frenchText + " -> " + english;
                    Toast.makeText(this, msg, Toast.LENGTH_LONG).show();

                    // Speak French, then close when speech finishes.
                    if (ttsReady) {
                        speakFrenchAndClose(frenchText);
                    } else {
                        // TTS not initialized yet — queue it; the init callback will speak it.
                        pendingSourceToSpeak = frenchText;
                        // Optional: if TTS fails to init, you might want a fallback finish after a short delay.
                    }
                })
                .addOnFailureListener(e -> {
                    Log.e(TAG, "Translation failed", e);
                    Toast.makeText(this, "Translation failed: " + e.getMessage(),
                            Toast.LENGTH_LONG).show();
                    finishNoAnim();
                });
    }


    private void speakFrenchAndClose(String frenchText) {
        if (tts == null || !ttsReady) {
            finishNoAnim();
            return;
        }

        String utteranceId = UUID.randomUUID().toString();

        // Flush queue so repeated taps don’t overlap
        tts.speak(frenchText, TextToSpeech.QUEUE_FLUSH, null, utteranceId);
    }
    */
}