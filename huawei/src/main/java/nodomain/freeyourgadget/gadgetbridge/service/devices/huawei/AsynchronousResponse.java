/*  NeonHealth – eigener Code (kein Gadgetbridge-Code), bis auf die beiden mit „Gadgetbridge-Original“
    markierten Methoden: Deren Ablauf ist 1:1 aus Gadgetbridges AsynchronousResponse.java übernommen
    (Datei-Upload- und Zifferblatt-Bestätigung sind unaufgeforderte Pakete vom Band, auf die mit
    weiteren Anfragen reagiert werden muss). Lizenz: AGPL-3.0 wie das Gesamtprojekt. */
package nodomain.freeyourgadget.gadgetbridge.service.devices.huawei;

import java.io.IOException;

import nodomain.freeyourgadget.gadgetbridge.devices.huawei.HuaweiPacket;
import nodomain.freeyourgadget.gadgetbridge.devices.huawei.packets.FileUpload;
import nodomain.freeyourgadget.gadgetbridge.devices.huawei.packets.Watchface;
import nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.Request;
import nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.SendFileUploadAck;
import nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.SendFileUploadChunk;
import nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.SendFileUploadComplete;
import nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.SendFileUploadHash;
import nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.SendWatchfaceConfirm;
import nodomain.freeyourgadget.gadgetbridge.service.devices.huawei.requests.SendWatchfaceOperation;

/**
 * Empfängt Pakete, die das Band von sich aus schickt (keine Antwort auf eine Anfrage),
 * z. B. Akku-Änderung, Puls, Synchronisations-Hinweise sowie die Schritte während eines
 * Datei-Uploads (Zifferblätter). Alles außer Datei-Upload/Zifferblatt wird an NeonHealth weitergegeben.
 */
public class AsynchronousResponse {
    private final HuaweiSupportProvider support;

    public AsynchronousResponse(HuaweiSupportProvider support) { this.support = support; }

    public void handleResponse(HuaweiPacket response) {
        try {
            // ResponseManager leitet spontane Antworten ohne Request.handleResponse weiter.
            // Vor dem ersten Zugriff sind Status, Datei-ID und Blockgröße noch null bzw. 0.
            if (response.serviceId == FileUpload.id ||
                    (response.serviceId == Watchface.id && response.commandId == Watchface.WatchfaceConfirm.id)) {
                response.parseTlv();
            }
            handleFileUpload(response);
            handleWatchfaceConfirm(response);
        } catch (Request.ResponseParseException | HuaweiPacket.ParseException e) {
            support.getHuaweiUploadManager().setFileUploadInfo(null);
            support.onUploadDone(false, "Antwort des Bands konnte nicht gelesen werden");
            return;
        }
        support.onAsynchronousPacket(response);
    }

    /** Gadgetbridge-Original (service/devices/huawei/AsynchronousResponse.java, handleFileUpload). */
    private void handleFileUpload(HuaweiPacket response) throws Request.ResponseParseException {
        if (response.serviceId != FileUpload.id) return;
        HuaweiUploadManager um = support.getHuaweiUploadManager();
        HuaweiUploadManager.FileUploadInfo info = um.getFileUploadInfo();
        if (response.commandId == FileUpload.FileInfoSend.id) {
            if (!(response instanceof FileUpload.FileInfoSend.Response))
                throw new Request.ResponseTypeMismatchException(response, FileUpload.FileInfoSend.Response.class);
            if (info == null) return;
            FileUpload.FileInfoSend.Response resp = (FileUpload.FileInfoSend.Response) response;
            if (resp.result != 100000) {
                if (info.getFileUploadCallback() != null) info.getFileUploadCallback().onError(resp.result);
                um.setFileUploadInfo(null);
            }
        } else if (response.commandId == FileUpload.FileHashSend.id) {
            if (!(response instanceof FileUpload.FileHashSend.Response))
                throw new Request.ResponseTypeMismatchException(response, FileUpload.FileHashSend.Response.class);
            if (info == null) return;
            FileUpload.FileHashSend.Response resp = (FileUpload.FileHashSend.Response) response;
            info.setFileId(resp.fileId);
            try {
                new SendFileUploadHash(support, um).doPerform();
            } catch (IOException e) { /* ignoriert, Band meldet sich nicht erneut */ }
        } else if (response.commandId == FileUpload.FileUploadConsultAck.id) {
            if (!(response instanceof FileUpload.FileUploadConsultAck.Response))
                throw new Request.ResponseTypeMismatchException(response, FileUpload.FileUploadConsultAck.Response.class);
            if (info == null) return;
            FileUpload.FileUploadConsultAck.Response resp = (FileUpload.FileUploadConsultAck.Response) response;
            info.setFileUploadParams(resp.fileUploadParams);
            try {
                if (info.getFileUploadCallback() != null) info.getFileUploadCallback().onUploadStart();
                new SendFileUploadAck(support, resp.fileUploadParams.no_encrypt, info.getFileId()).doPerform();
            } catch (IOException e) { /* ignoriert */ }
        } else if (response.commandId == FileUpload.FileNextChunkParams.id) {
            if (!(response instanceof FileUpload.FileNextChunkParams))
                throw new Request.ResponseTypeMismatchException(response, FileUpload.FileNextChunkParams.class);
            if (info == null) return;
            FileUpload.FileNextChunkParams resp = (FileUpload.FileNextChunkParams) response;
            if (resp.bytesUploaded < 0 || resp.bytesUploaded >= info.getFileSize() ||
                    resp.nextchunkSize <= 0 || info.getUnitSize() <= 0) {
                throw new Request.ResponseParseException("Ungültige Blockanforderung");
            }
            info.setUploadChunkSize(Math.min(resp.nextchunkSize, info.getFileSize() - resp.bytesUploaded));
            info.setCurrentUploadPosition(resp.bytesUploaded);
            int progress = Math.round(((float) resp.bytesUploaded / (float) info.getFileSize()) * 100);
            try {
                if (info.getFileUploadCallback() != null) info.getFileUploadCallback().onUploadProgress(progress);
                new SendFileUploadChunk(support, um).doPerform();
            } catch (IOException e) { /* ignoriert */ }
        } else if (response.commandId == FileUpload.FileUploadResult.id) {
            if (info == null) return;
            try {
                new SendFileUploadComplete(support, info.getFileId()).doPerform();
                if (info.getFileUploadCallback() != null) info.getFileUploadCallback().onUploadComplete();
                um.setFileUploadInfo(null);
            } catch (IOException e) { /* ignoriert */ }
        } else if (response.commandId == FileUpload.FileUploadDeviceResponse.id) {
            if (info == null) return;
            FileUpload.FileUploadDeviceResponse.Response resp = (FileUpload.FileUploadDeviceResponse.Response) response;
            if (info.getFileId() == resp.fileId) {
                if (info.getFileUploadCallback() != null) info.getFileUploadCallback().onError(resp.code);
                um.setFileUploadInfo(null);
            }
        }
    }

    /** Gadgetbridge-Original (service/devices/huawei/AsynchronousResponse.java, handleWatchface). */
    private void handleWatchfaceConfirm(HuaweiPacket response) throws Request.ResponseParseException {
        if (response.serviceId != Watchface.id || response.commandId != Watchface.WatchfaceConfirm.id) return;
        if (!(response instanceof Watchface.WatchfaceConfirm.Response))
            throw new Request.ResponseTypeMismatchException(response, Watchface.WatchfaceConfirm.class);
        try {
            Watchface.WatchfaceConfirm.Response resp = (Watchface.WatchfaceConfirm.Response) response;
            new SendWatchfaceConfirm(support, resp.fileName).doPerform();
            if (resp.reportType == 0x02) {
                new SendWatchfaceOperation(support, resp.fileName, Watchface.WatchfaceOperation.operationActive).doPerform();
            }
        } catch (IOException e) { /* ignoriert */ }
    }
}
