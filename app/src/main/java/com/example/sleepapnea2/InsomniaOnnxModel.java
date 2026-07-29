package com.example.sleepapnea2;

import android.content.Context;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtSession;

/**
 * Runs the trained 7-day Gradient Boosting insomnia model.
 *
 * Both files must sit in app/src/main/assets/ :
 *      insomnia_7day_gb.onnx
 *      model_meta.json
 *
 * IMPORTANT — this model expects 7-DAY AVERAGES, not a single day's values:
 *
 *      avg_sleep_duration        hours,   mean of the last 7 nights
 *      avg_quality_of_sleep      1..10,   mean
 *      avg_stress_level          1..10,   mean
 *      avg_work_hours            hours,   mean
 *      avg_screen_time_mins      minutes, mean
 *      avg_caffeine_mg           mg,      mean
 *      avg_dysfunction_days      0..7,    COUNT of days with daytime dysfunction
 *      BMI                       person-level
 *      mental_health_condition   person-level, text
 *
 * There is no "age" feature any more.
 *
 * The model has THREE classes (Insomnia / None / Parasomnia). The app only
 * reports insomnia; the third class exists so parasomnia cases are not forced
 * into the insomnia bucket. insomniaIndex from model_meta.json picks the right
 * probability column, so the class count never has to be hard-coded here.
 */
public final class InsomniaOnnxModel {

    private static final String TAG = "InsomniaOnnxModel";
    private static final String MODEL_ASSET = "insomnia_7day_gb.onnx";
    private static final String META_ASSET  = "model_meta.json";

    // Feature names — must match model_meta.json exactly.
    public static final String F_SLEEP      = "avg_sleep_duration";
    public static final String F_QUALITY    = "avg_quality_of_sleep";
    public static final String F_STRESS     = "avg_stress_level";
    public static final String F_WORK       = "avg_work_hours";
    public static final String F_SCREEN     = "avg_screen_time_mins";
    public static final String F_CAFFEINE   = "avg_caffeine_mg";
    public static final String F_DYSFUNCTION= "avg_dysfunction_days";
    public static final String F_BMI        = "BMI";
    public static final String F_CONDITION  = "mental_health_condition";

    private static volatile InsomniaOnnxModel instance;

    private final OrtEnvironment env;
    private final OrtSession session;

    private final String inputName;
    private final String[] featureOrder;
    private final int insomniaIndex;
    private final Map<String, Map<String, Integer>> encoders = new HashMap<>();
    private final Map<String, float[]> ranges = new HashMap<>();

    private boolean warnedOutOfRange = false;

    // ──────────────────────────────────────────────────────────────
    //  Construction
    // ──────────────────────────────────────────────────────────────

    /** Shared instance, or null if the model could not be loaded. */
    public static InsomniaOnnxModel get(Context context) {
        if (instance == null) {
            synchronized (InsomniaOnnxModel.class) {
                if (instance == null) {
                    try {
                        instance = new InsomniaOnnxModel(context.getApplicationContext());
                        Log.d(TAG, "model loaded");
                    } catch (Exception e) {
                        Log.e(TAG, "could not load model: " + e.getMessage(), e);
                        return null;
                    }
                }
            }
        }
        return instance;
    }

    private InsomniaOnnxModel(Context context) throws Exception {
        byte[] modelBytes = readAsset(context, MODEL_ASSET);
        env = OrtEnvironment.getEnvironment();
        session = env.createSession(modelBytes, new OrtSession.SessionOptions());

        JSONObject meta = new JSONObject(new String(readAsset(context, META_ASSET), "UTF-8"));

        inputName = meta.has("input_name") ? meta.getString("input_name") : "X";

        JSONArray order = meta.getJSONArray("feature_order");
        featureOrder = new String[order.length()];
        for (int i = 0; i < order.length(); i++) featureOrder[i] = order.getString(i);

        insomniaIndex = meta.getInt("insomnia_index");

        JSONObject encObj = meta.getJSONObject("categorical_encoders");
        JSONArray encKeys = encObj.names();
        if (encKeys != null) {
            for (int i = 0; i < encKeys.length(); i++) {
                String col = encKeys.getString(i);
                JSONObject m = encObj.getJSONObject(col);
                JSONArray cats = m.names();
                Map<String, Integer> map = new LinkedHashMap<>();
                if (cats != null) {
                    for (int j = 0; j < cats.length(); j++) {
                        String cat = cats.getString(j);
                        map.put(cat, m.getInt(cat));
                    }
                }
                encoders.put(col, map);
            }
        }

        if (meta.has("feature_ranges")) {
            JSONObject rObj = meta.getJSONObject("feature_ranges");
            JSONArray rKeys = rObj.names();
            if (rKeys != null) {
                for (int i = 0; i < rKeys.length(); i++) {
                    String col = rKeys.getString(i);
                    JSONObject r = rObj.getJSONObject(col);
                    ranges.put(col, new float[]{(float) r.getDouble("min"),
                            (float) r.getDouble("max")});
                }
            }
        }

        Log.d(TAG, "features=" + featureOrder.length + " insomniaIndex=" + insomniaIndex
                + " order=" + java.util.Arrays.toString(featureOrder));
    }

    private static byte[] readAsset(Context context, String name) throws Exception {
        InputStream in = context.getAssets().open(name);
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
            return out.toByteArray();
        } finally {
            in.close();
        }
    }

    // ──────────────────────────────────────────────────────────────
    //  Inference
    // ──────────────────────────────────────────────────────────────

    /**
     * All arguments are 7-DAY AVERAGES except dysfunctionDays (a 0..7 count),
     * BMI and condition (person-level).
     *
     * @return probability of Insomnia, 0f..1f. -1f if inference failed.
     */
    public float predictProbability(float avgSleepHours, float avgQuality, float avgStress,
                                    float avgWorkHours, float avgScreenMins, float avgCaffeineMg,
                                    int dysfunctionDays, float bmi, String condition) {

        Map<String, Object> values = new HashMap<>();
        values.put(F_SLEEP,      avgSleepHours);
        values.put(F_QUALITY,    avgQuality);
        values.put(F_STRESS,     avgStress);
        values.put(F_WORK,       avgWorkHours);
        values.put(F_SCREEN,     avgScreenMins);
        values.put(F_CAFFEINE,   avgCaffeineMg);
        values.put(F_DYSFUNCTION,(float) dysfunctionDays);
        values.put(F_BMI,        bmi);
        values.put(F_CONDITION,  normaliseCondition(condition));

        return predictProbability(values);
    }

    /** Generic entry: feature name -> Float (numeric) or String (categorical). */
    public float predictProbability(Map<String, Object> values) {
        List<String> warnings = new ArrayList<>();
        float[] input = buildFeatureVector(featureOrder, encoders, ranges, values, warnings);

        if (!warnedOutOfRange) {
            for (String warn : warnings) Log.w(TAG, warn);
            if (!warnings.isEmpty()) warnedOutOfRange = true;
        }

        // The exact vector handed to ONNX. Compare against the notebook's
        // debug_vector(...) output when checking that app and model agree.
        Log.d(TAG, "input vector " + describeVector(featureOrder, input));

        OnnxTensor tensor = null;
        OrtSession.Result result = null;
        try {
            tensor = OnnxTensor.createTensor(env, FloatBuffer.wrap(input),
                    new long[]{1, featureOrder.length});
            Map<String, OnnxTensor> in = new HashMap<>();
            in.put(inputName, tensor);

            result = session.run(in);
            // output 0 = label (int64), output 1 = probabilities (float[1][nClasses])
            float[][] probs = (float[][]) result.get(1).getValue();
            return probs[0][insomniaIndex];
        } catch (Exception e) {
            Log.e(TAG, "inference failed: " + e.getMessage(), e);
            return -1f;
        } finally {
            if (result != null) try { result.close(); } catch (Exception ignored) { }
            if (tensor != null) try { tensor.close(); } catch (Exception ignored) { }
        }
    }

    // ──────────────────────────────────────────────────────────────
    //  Feature vector construction
    //  Pure and static so it can be unit-tested against the Python side.
    // ──────────────────────────────────────────────────────────────

    static float[] buildFeatureVector(String[] featureOrder,
                                      Map<String, Map<String, Integer>> encoders,
                                      Map<String, float[]> ranges,
                                      Map<String, Object> values,
                                      List<String> warnings) {
        float[] input = new float[featureOrder.length];

        for (int i = 0; i < featureOrder.length; i++) {
            String name = featureOrder[i];
            Object raw = values.get(name);
            float v;

            Map<String, Integer> enc = encoders.get(name);
            if (enc != null) {
                String key = raw == null ? null : String.valueOf(raw);
                Integer code = key == null ? null : enc.get(key);
                if (code == null) {
                    if (warnings != null) {
                        warnings.add("unknown category '" + key + "' for " + name
                                + " -> using No Condition");
                    }
                    code = enc.containsKey("No Condition") ? enc.get("No Condition") : 0;
                }
                v = code.floatValue();
            } else if (raw instanceof Number) {
                v = ((Number) raw).floatValue();
            } else {
                if (warnings != null) warnings.add("missing value for " + name + " -> 0");
                v = 0f;
            }

            // Clamp to the range the model was trained on. Note that 7-day
            // AVERAGES span a narrower range than single days (averaging pulls
            // values toward the mean), e.g. avg_caffeine_mg tops out around
            // 201 mg even though one day can be 450 mg. Clamping is correct:
            // the model has never seen an average beyond that.
            float[] r = ranges.get(name);
            if (r != null && (v < r[0] || v > r[1])) {
                if (warnings != null) {
                    warnings.add(String.format(Locale.US,
                            "%s=%.2f outside training range [%.2f, %.2f] - clamped",
                            name, v, r[0], r[1]));
                }
                v = Math.max(r[0], Math.min(r[1], v));
            }

            input[i] = v;
        }
        return input;
    }

    static String describeVector(String[] featureOrder, float[] v) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < v.length; i++) {
            if (i > 0) sb.append(", ");
            sb.append(featureOrder[i]).append('=')
                    .append(String.format(Locale.US, "%.4f", v[i]));
        }
        return sb.append(']').toString();
    }

    // ──────────────────────────────────────────────────────────────
    //  Input hygiene
    // ──────────────────────────────────────────────────────────────

    /**
     * DisorderActivity returns enum-ish names ("NONE", "ANXIETY", …) while the
     * model was trained on "No Condition", "Anxiety", "Depression", "PTSD",
     * "Bipolar". Map loosely so a spelling change can't silently break things.
     *
     * Getting this wrong is dangerous rather than merely wrong: "NONE" is not
     * a trained category, so without normalisation it would fall through to
     * code 0 — which is Anxiety — and every healthy user would be scored as
     * anxious.
     */
    public static String normaliseCondition(String raw) {
        if (raw == null) return "No Condition";
        String c = raw.trim().toUpperCase(Locale.US);
        if (c.isEmpty())           return "No Condition";
        if (c.contains("ANXI"))    return "Anxiety";
        if (c.contains("DEPRESS")) return "Depression";
        if (c.contains("PTSD") || c.contains("TRAUMA")) return "PTSD";
        if (c.contains("BIPOLAR")) return "Bipolar";
        return "No Condition";   // NONE, NORMAL, HEALTHY, unknown
    }

    /** Risk band matching model_meta.json (LOW <0.40, MODERATE <0.70, HIGH). */
    public static String riskBand(float probability) {
        if (probability >= 0.70f) return "HIGH";
        if (probability >= 0.40f) return "MODERATE";
        return "LOW";
    }

    public void close() {
        try { session.close(); } catch (Exception ignored) { }
    }
}