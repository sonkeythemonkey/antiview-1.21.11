package net.antiview.core;

import java.text.Normalizer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads a spectator count from server text, including servers' small-caps lettering. */
public final class ViewerCount {
    public static final String DEFAULT =
            "(?i)spectat\\w*[^\\p{L}\\d]{0,4}(\\d+)|(\\d+)[^\\p{L}\\d]{0,4}spectat\\w*";
    private static final String SMALL = "ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘǫʀꜱᴛᴜᴠᴡʏᴢѕ";
    private static final String PLAIN = "abcdefghijklmnopqrstuvwyzs";

    public static int read(String text, Pattern pattern) {
        String s = Normalizer.normalize(text.replaceAll("\u00a7.", ""), Normalizer.Form.NFKC);
        StringBuilder plain = new StringBuilder(s.length());
        for (char c : s.toCharArray()) {
            int i = SMALL.indexOf(c);
            plain.append(i < 0 ? c : PLAIN.charAt(i));
        }
        Matcher m = pattern.matcher(plain);
        if (!m.find()) return 0;
        for (int g = 1; g <= m.groupCount(); g++) {
            if (m.group(g) == null) continue;
            try {
                return Integer.parseInt(m.group(g));
            } catch (NumberFormatException e) {
                return 0;
            }
        }
        return 0;
    }
}
