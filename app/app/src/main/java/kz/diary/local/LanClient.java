package kz.diary.local;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import javax.net.ssl.*;
import org.json.JSONObject;

final class LanClient {
    static JSONObject request(Context context, Pairing p, String endpoint, JSONObject body) throws Exception {
        ConnectivityManager manager = context.getSystemService(ConnectivityManager.class);
        Network wifi = null;
        for (Network network : manager.getAllNetworks()) {
            NetworkCapabilities caps = manager.getNetworkCapabilities(network);
            if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
                    !caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) { wifi = network; break; }
        }
        if (wifi == null) throw new IOException("Нет соединения по Wi‑Fi.");
        byte[] expected = new byte[32];
        for (int i = 0; i < 32; i++) expected[i] = (byte) Integer.parseInt(p.pin.substring(i*2,i*2+2),16);
        URL url = new URL("https",p.host,p.port,endpoint);
        HttpsURLConnection connection = (HttpsURLConnection) wifi.openConnection(url, Proxy.NO_PROXY);
        SSLContext tls = SSLContext.getInstance("TLS");
        tls.init(null, new TrustManager[]{ new X509TrustManager() {
            public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
            public void checkClientTrusted(X509Certificate[] chain, String type) throws CertificateException {
                throw new CertificateException("Unexpected client certificate");
            }
            public void checkServerTrusted(X509Certificate[] chain, String type) throws CertificateException {
                if (chain == null || chain.length == 0) throw new CertificateException("No certificate");
                try {
                    chain[0].checkValidity();
                    if (!MessageDigest.isEqual(expected, MessageDigest.getInstance("SHA-256").digest(chain[0].getEncoded())))
                        throw new CertificateException("Certificate pin does not match");
                } catch (CertificateException e) { throw e; }
                catch (Exception e) { throw new CertificateException(e); }
            }
        }}, null);
        try {
            connection.setSSLSocketFactory(tls.getSocketFactory());
            connection.setHostnameVerifier((name, session) -> p.host.equals(name));
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(4000);
            connection.setReadTimeout(6000);
            connection.setRequestProperty("Authorization","Bearer "+p.token);
            connection.setRequestProperty("Connection", "close");
            connection.setRequestProperty("Accept", "application/json");
            if (body != null) {
                byte[] bytes = body.toString().getBytes(StandardCharsets.UTF_8);
                connection.setRequestMethod("POST"); connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type","application/json; charset=utf-8");
                connection.setFixedLengthStreamingMode(bytes.length);
                try (OutputStream stream = connection.getOutputStream()) { stream.write(bytes); }
            }
            int code = connection.getResponseCode();
            if (code == 401 || code == 403) throw new IOException("ПК отклонил ключ подключения.");
            if (code != 200) throw new IOException("ПК вернул ошибку " + code + ".");
            try (InputStream stream = connection.getInputStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[8192]; int got;
                while ((got = stream.read(buffer)) != -1) {
                    if (out.size()+got > 4*1024*1024) throw new IOException("Дневник слишком большой.");
                    out.write(buffer,0,got);
                }
                return new JSONObject(new String(out.toByteArray(), StandardCharsets.UTF_8));
            }
        } finally { connection.disconnect(); }
    }
    private LanClient() {}
}
