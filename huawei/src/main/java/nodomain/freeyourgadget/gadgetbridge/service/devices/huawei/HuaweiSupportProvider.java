/*  NeonHealth – eigene Steuerklasse für die Huawei-Verbindung (kein Gadgetbridge-Code).
    Ersetzt die gleichnamige Gadgetbridge-Klasse und bietet die Methoden, die die übernommenen
    Huawei-Anfragen erwarten. Der Verbindungsablauf (Link-Parameter → Sicherheitsaushandlung →
    Anmeldung → Einrichtung) folgt der in Gadgetbridge dokumentierten Reihenfolge.
    Lizenz: AGPL-3.0 (wie das Gesamtprojekt). */
package nodomain.freeyourgadget.gadgetbridge.service.devices.huawei;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;

import java.io.IOException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;

import de.neonhealth.huawei.Transport;
import kotlin.Triple;
import nodomain.freeyourgadget.gadgetbridge.devices.huawei.HuaweiCoordinator;
import nodomain.freeyourgadget.gadgetbridge.devices.huawei.HuaweiCoordinator.HuaweiDeviceType;
import nodomain.freeyourgadget.gadgetbridge.devices.huawei.HuaweiPacket;
import nodomain.freeyourgadget.gadgetbridge.devices.huawei.HuaweiState;
import nodomain.freeyourgadget.gadgetbridge.devices.huawei.HuaweiStressParser;
import nodomain.freeyourgadget.gadgetbridge.devices.huawei.packets.Weather;
import nodomain.freeyourgadget.gadgetbridge.deviceevents.GBDeviceEvent;
import nodomain.freeyourgadget.gadgetbridge.impl.GBDevice;
import nodomain.freeyourgadget.gadgetbridge.model.Alarm;
import nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.datasync.HuaweiDataSyncNotificationPictures;
import nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.GetAuthRequest;
import nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.GetBatteryLevelRequest;
import nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.GetBondParamsRequest;
import nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.GetBondRequest;
import nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.GetHiChainPakeRequest;
import nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.GetHiChainRequest;
import nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.GetLinkParamsRequest;
import nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.GetPincodeRequest;
import nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.GetProductInformationRequest;
import nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.GetSecurityNegotiationRequest;
import nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.GetSupportedServicesRequest;
import nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.Request;
import nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.Request.RequestCallback;
import nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.SetTimeRequest;

public class HuaweiSupportProvider {

    /** Rückmeldungen an NeonHealth. */
    public interface Listener {
        void onConnectionState(String state, String detail);
        void onBattery(int percent);
        void onTotals(int steps, int calories, int distanceMeters);
        /** Minutenwerte (Zeitstempel in Sekunden). Nicht gemessene Werte sind 0 oder negativ. */
        void onStepSample(int timestamp, int steps, int calories, int distance, int spo2, int heartRate, int restingHeartRate);
        void onSleepActivities(List<Triple<Integer, Integer, Byte>> data, byte source);
        void onAlarms(Alarm[] alarms);
        void onDeviceEvent(GBDeviceEvent event);
        void onAsynchronousPacket(HuaweiPacket packet);
        void onWatchfaces(java.util.List<nodomain.freeyourgadget.gadgetbridge.impl.GBDeviceApp> apps);
        void onUploadProgress(int percent);
        void onUploadDone(boolean success, String message);
        /** Grundeinrichtung abgeschlossen, weitere Abfragen sind jetzt möglich. */
        void onReady();
    }

    public static final String STATE_AUTHENTICATING = "AUTHENTICATING";
    public static final String STATE_INITIALIZING = "INITIALIZING";
    public static final String STATE_READY = "READY";
    public static final String STATE_ERROR = "ERROR";

    private final Context context;
    private final GBDevice device;
    private final Transport transport;
    private final Listener listener;
    private final SharedPreferences store;
    private final HuaweiCoordinator coordinator = new HuaweiCoordinator();
    private final HuaweiState state;
    private final HuaweiPacket.ParamsProvider paramsProvider = new HuaweiPacket.ParamsProvider();
    private final ResponseManager responseManager;
    private final HuaweiDualChannelHelper dualChannelHelper = new HuaweiDualChannelHelper();
    private final HuaweiWatchfaceManager watchfaceManager = new HuaweiWatchfaceManager(this);
    private final HuaweiUploadManager uploadManager = new HuaweiUploadManager(this);
    public HuaweiWatchfaceManager getHuaweiWatchfaceManager() { return watchfaceManager; }
    public HuaweiUploadManager getHuaweiUploadManager() { return uploadManager; }

    /** Zifferblätter: an die Oberfläche weitergeben. */
    public void setGbWatchFaces(java.util.List<nodomain.freeyourgadget.gadgetbridge.impl.GBDeviceApp> apps) {
        listener.onWatchfaces(apps);
    }
    private final HuaweiDataSyncNotificationPictures notificationPictures = new HuaweiDataSyncNotificationPictures();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final SecureRandom random = new SecureRandom();

    private byte protocolVersion = 0x02;
    private short msgId = 0;
    private HuaweiStressParser.StressData lastStressData = null;
    private boolean firstConnection;

    public HuaweiSupportProvider(Context context, GBDevice device, Transport transport, Listener listener) {
        this.context = context.getApplicationContext();
        this.device = device;
        this.transport = transport;
        this.listener = listener;
        this.store = this.context.getSharedPreferences("huawei_auth_" + device.getAddress().replace(":", ""), Context.MODE_PRIVATE);
        this.state = new HuaweiState(device.getAddress());
        this.responseManager = new ResponseManager(this);
        this.firstConnection = !store.contains("secret_key");
        byte[] key = getSecretKey();
        if (key != null) paramsProvider.setSecretKey(key);
    }

    // ------------------------------------------------------------------
    // Datenfluss vom Band
    // ------------------------------------------------------------------

    /** Vom Bluetooth-Transport aufrufen, wenn das Band Daten schickt (Lese-Charakteristik). */
    public void onDataReceived(byte[] data) {
        responseManager.handleData(data);
    }

    /** Wird von {@link AsynchronousResponse} aufgerufen. */
    void onAsynchronousPacket(HuaweiPacket packet) {
        listener.onAsynchronousPacket(packet);
    }

    /** Wird von {@link AsynchronousResponse} aufgerufen, wenn ein Datei-Upload nicht gelesen werden konnte. */
    void onUploadDone(boolean success, String message) {
        listener.onUploadDone(success, message);
    }

    // ------------------------------------------------------------------
    // Verbindungsablauf
    // ------------------------------------------------------------------

    /** Einmalig über den regulären Bestätigungsdialog koppeln. Gespeicherte Daten nicht vorab löschen. */
    public void requestPairing() {
        firstConnection = true;
    }

    /** Startet Anmeldung und Einrichtung, sobald die Bluetooth-Verbindung steht. */
    public void startAuthentication() {
        synchronized (this) { dynamicStarted = false; setupFinished = false; }
        listener.onConnectionState(STATE_AUTHENTICATING, firstConnection ? "Erstkopplung" : "Wiederverbindung");
        try {
            final nodomain.freeyourgadget.gadgetbridge.service.btle.TransactionBuilder builder = createLeTransactionBuilder("Verbinden");
            final GetLinkParamsRequest linkParamsReq = new GetLinkParamsRequest(this, builder);
            linkParamsReq.setFinalizeReq(new RequestCallback() {
                @Override public void call() { dealWithSecurity(linkParamsReq); }
                @Override public void handleException(Request.ResponseParseException e) { fail("Link-Parameter ungültig", e); }
            });
            linkParamsReq.doPerform();
            builder.queue();
        } catch (IOException e) {
            fail("Link-Parameter konnten nicht gesendet werden", e);
        }
    }

    private boolean isHiChain() {
        byte t = paramsProvider.getDeviceSupportType();
        return t == 0x01 || t == 0x02 || t == 0x03 || t == 0x04;
    }

    private static boolean isHiChain3(int authType) {
        return (authType ^ 0x01) == 0x04 || (authType ^ 0x02) == 0x04;
    }

    private void dealWithSecurity(final Request linkParamsReq) {
        try {
            if (!isHiChain()) {
                normalAuth(linkParamsReq);
                return;
            }
            paramsProvider.setAuthMode(paramsProvider.getDeviceSupportType() == 4 ? (byte) 4 : (byte) 2);
            final GetSecurityNegotiationRequest nego = new GetSecurityNegotiationRequest(this);
            nego.setFinalizeReq(new RequestCallback() {
                @Override public void call() {
                    if (coordinator.supportsHiChainPake()) {
                        hiChainPake(nego.responseNonce, nego.honorPairType == 0x02);
                    } else if (nego.authType == 0x0186A0 || isHiChain3(nego.authType)) {
                        hiChain();
                    } else if (nego.authType == 0x01 || nego.authType == 0x02) {
                        hiChainLite(linkParamsReq);
                    } else {
                        fail("Unbekannte Anmeldeart 0x" + Integer.toHexString(nego.authType), null);
                    }
                }
                @Override public void handleException(Request.ResponseParseException e) { fail("Sicherheitsaushandlung fehlgeschlagen", e); }
            });
            nego.doPerform();
        } catch (IOException e) {
            fail("Sicherheitsaushandlung konnte nicht gesendet werden", e);
        }
    }

    private final RequestCallback configureCallback = new RequestCallback() {
        @Override public void call() { configure(); }
        @Override public void timeout(Request request) { fail("Zeitüberschreitung bei der Anmeldung", null); }
        @Override public void handleException(Request.ResponseParseException e) { fail("Anmeldung abgelehnt", e); }
    };

    private void hiChain() {
        try {
            GetHiChainRequest req = new GetHiChainRequest(this, firstConnection);
            req.setFinalizeReq(configureCallback);
            if (firstConnection) {
                GetPincodeRequest pin = new GetPincodeRequest(this);
                pin.nextRequest(req);
                pin.doPerform();
            } else {
                req.doPerform();
            }
        } catch (IOException e) {
            fail("HiChain-Anmeldung fehlgeschlagen", e);
        }
    }

    private void hiChainPake(byte[] nonce, boolean stsReconnect) {
        try {
            GetHiChainPakeRequest req = new GetHiChainPakeRequest(this, stsReconnect);
            req.serverNonce = nonce;
            req.setFinalizeReq(configureCallback);
            req.doPerform();
        } catch (IOException e) {
            fail("HiChain-PAKE-Anmeldung fehlgeschlagen", e);
        }
    }

    private void hiChainLite(Request linkParamsReq) {
        try {
            ensureSecretKey();
            GetAuthRequest auth = new GetAuthRequest(this, linkParamsReq);
            GetBondParamsRequest bondParams = new GetBondParamsRequest(this);
            GetBondRequest bond = new GetBondRequest(this);
            auth.nextRequest(bondParams);
            bondParams.nextRequest(bond);
            bondParams.setFinalizeReq(configureCallback);
            bond.setFinalizeReq(configureCallback);
            if (paramsProvider.getPinCode() == null && paramsProvider.getAuthVersion() != 0x02) {
                GetPincodeRequest pin = new GetPincodeRequest(this);
                pin.nextRequest(auth);
                pin.doPerform();
            } else {
                auth.doPerform();
            }
        } catch (IOException e) {
            fail("HiChain-Lite-Anmeldung fehlgeschlagen", e);
        }
    }

    private void normalAuth(Request linkParamsReq) {
        try {
            ensureSecretKey();
            GetAuthRequest auth = new GetAuthRequest(this, linkParamsReq);
            GetBondParamsRequest bondParams = new GetBondParamsRequest(this);
            GetBondRequest bond = new GetBondRequest(this);
            auth.nextRequest(bondParams);
            bondParams.nextRequest(bond);
            bondParams.setFinalizeReq(configureCallback);
            bond.setFinalizeReq(configureCallback);
            auth.doPerform();
        } catch (IOException e) {
            fail("Anmeldung fehlgeschlagen", e);
        }
    }

    /** Grundeinrichtung nach erfolgreicher Anmeldung. */
    private void configure() {
        firstConnection = false;
        listener.onConnectionState(STATE_INITIALIZING, "Einrichtung");
        try {
            List<Request> queue = new ArrayList<>();
            queue.add(new GetProductInformationRequest(this));
            queue.add(new SetTimeRequest(this, true));
            queue.add(new GetBatteryLevelRequest(this));
            // Muss als Letztes kommen: stößt die geräteabhängigen Dienste an (initializeDynamicServices).
            queue.add(new GetSupportedServicesRequest(this));
            for (int i = 1; i < queue.size(); i++) queue.get(i - 1).nextRequest(queue.get(i));
            queue.get(0).doPerform();
        } catch (IOException e) {
            fail("Einrichtung fehlgeschlagen", e);
        }
    }

    private boolean dynamicStarted = false;

    /**
     * Wird von den Fähigkeits-Anfragen aufgerufen, sobald bekannt ist, was das Band kann.
     * Schickt die vollständige Einrichtung (Konto, Zustimmungen, „Einrichtung abgeschlossen“,
     * Nutzerdaten, Ziele, Benachrichtigungen, Sprache, Zeitzone, Schlaf …). Erst danach betrachtet
     * das Band die Kopplung als erfolgreich. Jede Anfrage prüft selbst, ob das Band sie unterstützt.
     */
    public synchronized void initializeDynamicServices() {
        if (dynamicStarted) return;
        dynamicStarted = true;
        listener.onConnectionState(STATE_INITIALIZING, "Band wird eingerichtet …");
        try {
            final List<Request> q = new ArrayList<>();
            q.add(new nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.SendExtendedAccountRequest(this));
            q.add(new nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.GetSettingRelatedRequest(this));
            q.add(new nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.AcceptAgreementsRequest(this));
            q.add(new nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.SendReverseCapabilitiesRequest(this));
            q.add(new nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.SendSetUpDeviceStatusRequest(this));
            q.add(new nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.GetActivityTypeRequest(this));
            q.add(new nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.GetWearStatusRequest(this));
            q.add(new nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.GetConnectStatusRequest(this));
            q.add(new nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.GetDndLiftWristTypeRequest(this));
            q.add(new nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.SendDndDeleteRequest(this));
            q.add(new nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.SendDndAddRequest(this));
            q.add(new nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.SendMenstrualCapabilityRequest(this));
            q.add(new nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.SendNotifyHeartRateCapabilityRequest(this));
            q.add(new nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.SendNotifyRestHeartRateCapabilityRequest(this));
            q.add(new nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.SendFitnessUserInfoRequest(this));
            q.add(new nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.SendRunPaceConfigRequest(this));
            q.add(new nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.SendDeviceReportThreshold(this));
            q.add(new nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.SendHeartRateZonesConfig(this));
            q.add(new nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.SetMediumToStrengthThresholdRequest(this));
            q.add(new nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.SendFitnessGoalRequest(this));
            q.add(new nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.GetNotificationCapabilitiesRequest(this));
            q.add(new nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.GetNotificationConstraintsRequest(this));
            q.add(new nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.SendGetDefaultSwitch(this));
            q.add(new nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.SetActivateOnLiftRequest(this));
            q.add(new nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.SetWearLocationRequest(this));
            q.add(new nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.SetNavigateOnRotateRequest(this));
            q.add(new nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.SetNotificationRequest(this));
            q.add(new nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.SetWearMessagePushRequest(this));
            q.add(new nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.SetTimeZoneIdRequest(this));
            q.add(new nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.SetLanguageSettingRequest(this));
            q.add(new nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.SetDateFormatRequest(this));
            q.add(new nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.SetActivityReminderRequest(this));
            q.add(new nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.SetTruSleepRequest(this));
            q.add(new nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.SendSleepBreathRequest(this));
            q.add(new nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.SendCountryCodeRequest(this));
            q.add(new nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.GetWorkoutCapability(this));
            q.add(new nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.SendSetECGOpenRequest(this));
            q.add(new nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.GetEventAlarmList(this));
            q.add(new nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.GetSmartAlarmList(this));

            // Fehler einzelner Schritte nicht abbrechen lassen, sondern weitermachen
            final RequestCallback continueOnError = new RequestCallback() {
                @Override public void handleException(Request request, Request.ResponseParseException e) { request.handleNext(); }
            };
            final int initTimeout = 2000;
            for (int i = 0; i < q.size(); i++) {
                Request r = q.get(i);
                r.setupTimeoutUntilNext(r instanceof nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.SendSetUpDeviceStatusRequest ? 50 : initTimeout);
                if (i < q.size() - 1) {
                    r.setFinalizeReq(continueOnError);
                    r.nextRequest(q.get(i + 1));
                }
            }
            q.get(q.size() - 1).setFinalizeReq(new RequestCallback() {
                @Override public void call() { finishSetup(); }
                @Override public void handleException(Request request, Request.ResponseParseException e) { finishSetup(); }
                @Override public void timeout(Request request) { finishSetup(); }
            });
            q.get(0).doPerform();
        } catch (IOException e) {
            fail("Einrichtung des Bands fehlgeschlagen", e);
        }
    }

    private boolean setupFinished = false;

    private synchronized void finishSetup() {
        if (setupFinished) return;
        setupFinished = true;
        listener.onConnectionState(STATE_READY, "verbunden");
        listener.onReady();
    }

    private void fail(String message, Exception e) {
        String detail = e != null && e.getMessage() != null ? message + ": " + e.getMessage() : message;
        listener.onConnectionState(STATE_ERROR, detail);
    }

    // ------------------------------------------------------------------
    // Schlüssel und Kennungen (dauerhaft pro Band gespeichert)
    // ------------------------------------------------------------------

    private byte[] loadBytes(String key) {
        String v = store.getString(key, null);
        return v == null ? null : Base64.decode(v, Base64.NO_WRAP);
    }

    private void saveBytes(String key, byte[] value) {
        store.edit().putString(key, Base64.encodeToString(value, Base64.NO_WRAP)).apply();
    }

    private byte[] persistentRandom(String key, int length) {
        byte[] v = loadBytes(key);
        if (v == null) {
            v = new byte[length];
            random.nextBytes(v);
            saveBytes(key, v);
        }
        return v;
    }

    private void ensureSecretKey() {
        if (getSecretKey() == null) setSecretKey(persistentRandom("secret_key_seed", 16));
    }

    /** Vergisst die Kopplung (nach dem Entkoppeln vom Band). */
    public void forgetPairing() {
        store.edit().clear().apply();
    }

    // ------------------------------------------------------------------
    // Methoden, die die übernommenen Anfragen benutzen
    // ------------------------------------------------------------------

    public Context getContext() { return context; }
    public GBDevice getDevice() { return device; }
    public HuaweiState getDeviceState() { return state; }
    public HuaweiCoordinator getCoordinator() { return coordinator; }
    public HuaweiPacket.ParamsProvider getParamsProvider() { return paramsProvider; }
    public HuaweiDualChannelHelper getDualChannelHelper() { return dualChannelHelper; }
    public HuaweiDataSyncNotificationPictures getHuaweiDataSyncNotificationPictures() { return notificationPictures; }
    public boolean isBLE() { return true; }
    public HuaweiDeviceType getHuaweiType() { return HuaweiDeviceType.BLE; }
    public String getDeviceMac() { return device.getAddress(); }

    public byte getProtocolVersion() { return protocolVersion; }
    public void setProtocolVersion(byte protocolVersion) { this.protocolVersion = protocolVersion; }

    public byte[] getSecretKey() { return loadBytes("secret_key"); }
    public void setSecretKey(byte[] authKey) {
        saveBytes("secret_key", authKey);
        paramsProvider.setSecretKey(authKey);
    }

    /** Zufällige, dauerhaft gespeicherte Kennung dieses Handys gegenüber dem Band. */
    public byte[] getAndroidId() {
        byte[] raw = persistentRandom("android_id", 8);
        StringBuilder sb = new StringBuilder();
        for (byte b : raw) sb.append(String.format("%02x", b));
        return sb.toString().getBytes();
    }

    /** Zufällige, dauerhaft gespeicherte „MAC-Adresse“ dieses Handys (wie Gadgetbridge). */
    public byte[] getMacAddress() {
        byte[] raw = persistentRandom("mac_address", 6);
        StringBuilder sb = new StringBuilder("FF:FF:FF");
        for (int i = 3; i < 6; i++) sb.append(String.format(":%02X", raw[i]));
        return sb.toString().getBytes();
    }

    public byte[] getSerial() { return persistentRandom("serial", 6); }

    public byte[] getPakeIdentitySeed() { return persistentRandom("pake_seed", 32); }
    public byte[] getPakePeerAuthId() { return loadBytes("pake_peer_id"); }
    public byte[] getPakePeerAuthPk() { return loadBytes("pake_peer_pk"); }
    public void savePakePeerIdentity(byte[] peerAuthId, byte[] peerAuthPk) {
        saveBytes("pake_peer_id", peerAuthId);
        saveBytes("pake_peer_pk", peerAuthPk);
    }

    public short getNotificationId() {
        msgId = (short) (msgId < 256 ? msgId + 1 : 0);
        return msgId;
    }

    public HuaweiStressParser.StressData getLastStressData() { return lastStressData; }
    public void setLastStressData(HuaweiStressParser.StressData data) { lastStressData = data; }

    public void addInProgressRequest(Request request) { responseManager.addHandler(request); }
    public void removeInProgressRequests(Request request) { responseManager.removeHandler(request); }

    public nodomain.freeyourgadget.gadgetbridge.service.btle.TransactionBuilder createLeTransactionBuilder(String taskName) {
        return new nodomain.freeyourgadget.gadgetbridge.service.btle.TransactionBuilder(taskName, transport);
    }

    public nodomain.freeyourgadget.gadgetbridge.service.btbr.TransactionBuilder createBrTransactionBuilder(String taskName) {
        return new nodomain.freeyourgadget.gadgetbridge.service.btbr.TransactionBuilder();
    }

    // --- Daten an NeonHealth weitergeben ---

    public void addStepData(int timestamp, int steps, int calories, int distance, int spo, int heartrate, int restingHeartRate) {
        listener.onStepSample(timestamp, steps, calories, distance, spo, heartrate, restingHeartRate);
    }

    public void addTotalFitnessData(int steps, int calories, int distance) { listener.onTotals(steps, calories, distance); }
    public void addSleepActivities(List<Triple<Integer, Integer, Byte>> data, byte source) { listener.onSleepActivities(data, source); }
    public void saveAlarms(Alarm[] alarms) { listener.onAlarms(alarms); }
    public void evaluateGBDeviceEvent(GBDeviceEvent deviceEvent) { listener.onDeviceEvent(deviceEvent); }

    /** Akku wird von NeonHealth regelmäßig abgefragt; hier kein eigener Zeitgeber. */
    public boolean startBatteryRunnerDelayed() { return false; }

    public Weather.WeatherIcon openWeatherMapConditionCodeToHuaweiIcon(int conditionCode) {
        return Weather.WeatherIcon.UNKNOWN;
    }

    /** Für zeitversetzte Aufgaben der Anfragen (Hauptthread). */
    public Handler getHandler() { return handler; }
}
