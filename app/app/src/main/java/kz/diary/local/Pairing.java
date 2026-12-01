package kz.diary.local;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class Pairing {
    final String host, pin, token;
    final int port;
    Pairing(String host, int port, String pin, String token) {
        this.host = host.trim();
        this.port = port;
        this.pin = pin.trim().replace(":", "").toLowerCase(Locale.ROOT);
        this.token = token.trim();
        if (!privateIpv4(this.host) || port < 1 || port > 65535 ||
                !this.pin.matches("[0-9a-f]{64}") || !this.token.matches("[A-Za-z0-9_-]{43}"))
            throw new IllegalArgumentException("Проверь локальный IP, порт, отпечаток SHA‑256 и ключ.");
    }
    static Pairing parse(String code){
        Matcher m=Pattern.compile("diarylan://([0-9.]+):([0-9]{1,5})[?]pin=([0-9a-fA-F]{64})&token=([A-Za-z0-9_-]{43})").matcher(code.trim());
        if(!m.matches())throw new IllegalArgumentException("Не удалось прочитать строку подключения.");
        return new Pairing(m.group(1),Integer.parseInt(m.group(2)),m.group(3),m.group(4));
    }
    static boolean privateIpv4(String host) {
        if (!host.matches("(0|[1-9][0-9]{0,2})(\\.(0|[1-9][0-9]{0,2})){3}")) return false;
        String[] words = host.split("\\.");
        int[] v = new int[4];
        for (int i = 0; i < 4; i++) {
            v[i] = Integer.parseInt(words[i]); if (v[i] > 255) return false;
        }
        return v[0] == 10 || (v[0] == 172 && v[1] >= 16 && v[1] <= 31) || (v[0] == 192 && v[1] == 168);
    }
}
