package com.hojhz.shilian.plugins;

import android.content.Intent;
import android.os.Build;
import androidx.activity.result.ActivityResult;
import androidx.activity.result.contract.ActivityResultContract;
import androidx.health.connect.client.HealthConnectClient;
import androidx.health.connect.client.PermissionController;
import androidx.health.connect.client.permission.HealthPermission;
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord;
import androidx.health.connect.client.records.StepsRecord;
import androidx.health.connect.client.request.ReadRecordsRequest;
import androidx.health.connect.client.response.ReadRecordsResponse;
import androidx.health.connect.client.time.TimeRangeFilter;
import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.ActivityCallback;
import com.getcapacitor.annotation.CapacitorPlugin;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Collections;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import kotlin.coroutines.Continuation;
import kotlin.jvm.JvmClassMappingKt;
import kotlinx.coroutines.BuildersKt;
import kotlinx.coroutines.Dispatchers;

/**
 * 食练 · Health Connect 读活跃热量。
 *
 * 只申请 READ_ACTIVE_CALORIES_BURNED：小米运动健康写进 Health Connect 的「活动消耗」
 * 按日期读出，供首页/导出做运动抵扣。只读不写，避免把食练的训练估算回灌系统数据。
 *
 * suspend 调用统一经 BuildersKt.runBlocking(Dispatchers.IO, ...) 桥接，不占主线程。
 */
@CapacitorPlugin(name = "HealthConnect")
public class HealthConnectPlugin extends Plugin {

    private static final Set<String> READ_PERMS = Collections.unmodifiableSet(
        new HashSet<>(Arrays.asList(
            HealthPermission.READ_ACTIVE_CALORIES_BURNED,
            HealthPermission.READ_STEPS))
    );

    /** HC 1.1 的权限 extra 是 Parcelable proto，用官方 contract 构造/解析，别手搓 Intent。 */
    private static final ActivityResultContract<Set<String>, Set<String>> PERMISSION_CONTRACT =
        PermissionController.createRequestPermissionResultContract();

    /** SDK 状态：0 不可用 / 1 需更新 / 2 可用（同 HealthConnectClient.SDK_AVAILABLE）。 */
    @PluginMethod
    public void status(PluginCall call) {
        JSObject ret = new JSObject();
        int sdk = HealthConnectClient.getSdkStatus(getContext());
        ret.put("sdk", sdk);
        ret.put("available", sdk == HealthConnectClient.SDK_AVAILABLE);
        ret.put("reason", sdk == HealthConnectClient.SDK_AVAILABLE ? "available"
            : sdk == HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED
                ? "provider_update_required" : "unavailable");
        ret.put("androidSdk", Build.VERSION.SDK_INT);
        call.resolve(ret);
    }

    /** 打开系统 Health Connect 设置页。 */
    @PluginMethod
    public void openSettings(PluginCall call) {
        try {
            Intent intent = new Intent(HealthConnectClient.getHealthConnectSettingsAction());
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            getContext().startActivity(intent);
            call.resolve();
        } catch (Exception ex) {
            call.reject("open_settings_failed", ex.getMessage());
        }
    }

    /** 已授予的权限。 */
    @PluginMethod
    public void granted(PluginCall call) {
        if (!isAvailable(call)) return;
        try {
            HealthConnectClient client = HealthConnectClient.getOrCreate(getContext());
            Set<String> result = fetchGranted(client);
            if (result == null) result = Collections.emptySet();
            JSObject ret = new JSObject();
            ret.put("granted", new JSArray(result));
            ret.put("readCalories", result.contains(HealthPermission.READ_ACTIVE_CALORIES_BURNED));
            ret.put("readSteps", result.contains(HealthPermission.READ_STEPS));
            call.resolve(ret);
        } catch (Exception ex) {
            call.reject("hc_granted_failed", ex.getMessage());
        }
    }

    /** 申请读取活跃热量；结果经 @ActivityCallback 回传。 */
    @PluginMethod
    public void requestPermission(PluginCall call) {
        if (!isAvailable(call)) return;
        Intent intent = PERMISSION_CONTRACT.createIntent(getContext(), READ_PERMS);
        startActivityForResult(call, intent, "handlePermissionResult");
    }

    @ActivityCallback
    private void handlePermissionResult(PluginCall call, ActivityResult result) {
        if (call == null) return;
        Set<String> granted = PERMISSION_CONTRACT.parseResult(result.getResultCode(), result.getData());
        if (granted == null) granted = Collections.emptySet();
        JSObject ret = new JSObject();
        ret.put("granted", granted.contains(HealthPermission.READ_ACTIVE_CALORIES_BURNED));
        ret.put("readSteps", granted.contains(HealthPermission.READ_STEPS));
        ret.put("all", new JSArray(granted));
        call.resolve(ret);
    }

    /**
     * 读指定日期的活跃消耗（kcal）。
     * 入参 { dates: ["YYYY-MM-DD", ...] }，最多 400 天。
     * 返回 { authorized, calories: { "YYYY-MM-DD": kcal } }。
     */
    @PluginMethod
    public void readCalories(PluginCall call) {
        if (!isAvailable(call)) return;
        JSArray dates = call.getArray("dates");
        if (dates == null || dates.length() == 0) {
            call.reject("dates_required");
            return;
        }
        java.util.List<Object> raw;
        try {
            raw = dates.toList();
        } catch (Exception ex) {
            call.reject("dates_invalid", ex.getMessage());
            return;
        }
        if (raw.size() > 400) {
            call.reject("dates_too_many", "max 400 days");
            return;
        }
        try {
            HealthConnectClient client = HealthConnectClient.getOrCreate(getContext());
            Set<String> granted = fetchGranted(client);
            JSObject out = new JSObject();
            JSObject byDate = new JSObject();
            if (granted == null || !granted.contains(HealthPermission.READ_ACTIVE_CALORIES_BURNED)) {
                out.put("authorized", false);
                out.put("calories", byDate);
                call.resolve(out);
                return;
            }
            ZoneId zone = ZoneId.systemDefault();
            for (Object item : raw) {
                String day = String.valueOf(item);
                LocalDate local = LocalDate.parse(day);
                Instant start = local.atStartOfDay(zone).toInstant();
                Instant end = local.plusDays(1).atStartOfDay(zone).toInstant();
                byDate.put(day, Math.round(sumActiveKcal(client, start, end)));
            }
            out.put("authorized", true);
            out.put("calories", byDate);
            call.resolve(out);
        } catch (Exception ex) {
            call.reject("hc_read_failed", ex.getMessage());
        }
    }

    /**
     * 读指定日期的步数。入参 { dates: ["YYYY-MM-DD", ...] }，最多 400 天。
     * 返回 { authorized, steps: { "YYYY-MM-DD": n } }。
     * 国行小米运动健康只向 HC 共享「步数」而不共享卡路里，故以步数换算运动消耗。
     */
    @PluginMethod
    public void readSteps(PluginCall call) {
        if (!isAvailable(call)) return;
        JSArray dates = call.getArray("dates");
        if (dates == null || dates.length() == 0) {
            call.reject("dates_required");
            return;
        }
        java.util.List<Object> raw;
        try {
            raw = dates.toList();
        } catch (Exception ex) {
            call.reject("dates_invalid", ex.getMessage());
            return;
        }
        if (raw.size() > 400) {
            call.reject("dates_too_many", "max 400 days");
            return;
        }
        try {
            HealthConnectClient client = HealthConnectClient.getOrCreate(getContext());
            Set<String> granted = fetchGranted(client);
            JSObject out = new JSObject();
            JSObject byDate = new JSObject();
            if (granted == null || !granted.contains(HealthPermission.READ_STEPS)) {
                out.put("authorized", false);
                out.put("steps", byDate);
                call.resolve(out);
                return;
            }
            ZoneId zone = ZoneId.systemDefault();
            for (Object item : raw) {
                String day = String.valueOf(item);
                LocalDate local = LocalDate.parse(day);
                Instant start = local.atStartOfDay(zone).toInstant();
                Instant end = local.plusDays(1).atStartOfDay(zone).toInstant();
                byDate.put(day, sumSteps(client, start, end));
            }
            out.put("authorized", true);
            out.put("steps", byDate);
            call.resolve(out);
        } catch (Exception ex) {
            call.reject("hc_steps_failed", ex.getMessage());
        }
    }

    private long sumSteps(HealthConnectClient client, Instant start, Instant end) {
        try {
            ReadRecordsRequest<StepsRecord> req = new ReadRecordsRequest<>(
                JvmClassMappingKt.getKotlinClass(StepsRecord.class),
                TimeRangeFilter.between(start, end),
                Collections.emptySet(),
                false,
                1000,
                null
            );
            ReadRecordsResponse<StepsRecord> resp = fetchStepRecords(client, req);
            long sum = 0;
            if (resp != null) {
                for (StepsRecord rec : resp.getRecords()) {
                    sum += rec.getCount();
                }
            }
            return sum;
        } catch (Exception ex) {
            return 0;
        }
    }

    private double sumActiveKcal(HealthConnectClient client, Instant start, Instant end) {
        try {
            ReadRecordsRequest<ActiveCaloriesBurnedRecord> req = new ReadRecordsRequest<>(
                JvmClassMappingKt.getKotlinClass(ActiveCaloriesBurnedRecord.class),
                TimeRangeFilter.between(start, end),
                Collections.emptySet(),
                false,
                1000,
                null
            );
            ReadRecordsResponse<ActiveCaloriesBurnedRecord> resp = fetchRecords(client, req);
            double sum = 0;
            if (resp != null) {
                for (ActiveCaloriesBurnedRecord rec : resp.getRecords()) {
                    double v = rec.getEnergy().getKilocalories();
                    if (v > 0) sum += v;
                }
            }
            return sum;
        } catch (Exception ex) {
            return 0;
        }
    }

    private boolean isAvailable(PluginCall call) {
        int sdk = HealthConnectClient.getSdkStatus(getContext());
        if (sdk == HealthConnectClient.SDK_AVAILABLE) return true;
        call.reject("health_connect_unavailable", "sdk=" + sdk);
        return false;
    }

    /**
     * Kotlin 挂起函数编译到 JVM 后签名是 (..., Continuation<? super T>) -> Object，
     * 其返回值是 T 或 COROUTINE_SUSPENDED；runBlocking 会帮我们拿到最终的 T。
     * 这里按每个调用点的具体签名写死 continuation 类型，避免泛型擦除导致类型推断失败。
     */
    @SuppressWarnings("unchecked")
    private static Set<String> fetchGranted(HealthConnectClient client) {
        try {
            return (Set<String>) BuildersKt.runBlocking(
                Dispatchers.getIO(),
                (scope, cont) -> client.getPermissionController().getGrantedPermissions(
                    (Continuation<? super Set<String>>) cont
                )
            );
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException(e);
        }
    }

    @SuppressWarnings("unchecked")
    private static ReadRecordsResponse<ActiveCaloriesBurnedRecord> fetchRecords(
            HealthConnectClient client,
            ReadRecordsRequest<ActiveCaloriesBurnedRecord> req) {
        try {
            return (ReadRecordsResponse<ActiveCaloriesBurnedRecord>) BuildersKt.runBlocking(
                Dispatchers.getIO(),
                (scope, cont) -> client.readRecords(
                    req,
                    (Continuation<? super ReadRecordsResponse<ActiveCaloriesBurnedRecord>>) cont
                )
            );
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException(e);
        }
    }

    @SuppressWarnings("unchecked")
    private static ReadRecordsResponse<StepsRecord> fetchStepRecords(
            HealthConnectClient client,
            ReadRecordsRequest<StepsRecord> req) {
        try {
            return (ReadRecordsResponse<StepsRecord>) BuildersKt.runBlocking(
                Dispatchers.getIO(),
                (scope, cont) -> client.readRecords(
                    req,
                    (Continuation<? super ReadRecordsResponse<StepsRecord>>) cont
                )
            );
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException(e);
        }
    }
}
