package studio.nexttake;

import java.util.*;
import java.util.regex.Pattern;
import java.text.Normalizer;

final class Script {
    static final int LIMIT = 200000;
    static final String SAMPLE = """
            # First take

            ## Hook
            What if you could film a whole video without memorizing a single line?

            ## The trick
            Break your script into small scenes. Read one at a time, at your own pace.

            ## Retake
            Miss a word? Stop and try this scene again. Your earlier takes are safe.

            ## Wrap
            When you're happy with a take, tap Next. That's a wrap!
            """;
    final String title;
    final List<Scene> scenes = new ArrayList<>();
    static class Scene {
        final String label, words;
        Scene(String label, String words) { this.label = label; this.words = words; }
    }
    Script(String raw) {
        if (raw.length() > LIMIT) throw new IllegalArgumentException("Use a script under 200,000 characters.");
        String s = raw.replace("\uFEFF", "").replace("\r\n", "\n").replace('\r','\n').trim();
        if (s.indexOf('\0') >= 0) throw new IllegalArgumentException("Choose a UTF-8 text file.");
        if (s.startsWith("# ")) {
            int end = s.indexOf('\n');
            title = (end < 0 ? s : s.substring(0,end)).substring(2).trim();
            s = end < 0 ? "" : s.substring(end+1).trim();
        } else title = "Untitled";
        boolean named = Pattern.compile("(?m)^##[ \\t]+").matcher(s).find();
        boolean divider = Pattern.compile("(?m)^---[ \\t]*$").matcher(s).find();
        String sep = named || divider ? "(?m)(?=^##[ \\t]+)|^---[ \\t]*$" : "\n[ \\t]*\n+";
        for (String part : s.split(sep)) {
            part = part.trim();
            if (part.isEmpty()) continue;
            String label = "";
            if (part.startsWith("## ")) {
                int end = part.indexOf('\n');
                if (end < 0) throw new IllegalArgumentException("Add lines for " + part.substring(3,Math.min(40,part.length())));
                label = part.substring(3,end).trim();
                part = part.substring(end+1).trim();
            }
            scenes.add(new Scene(label.isEmpty() ? "Scene " + (scenes.size()+1) : label, part));
        }
        if (scenes.isEmpty()) throw new IllegalArgumentException("Add a scene first.");
        if (scenes.size()>500) throw new IllegalArgumentException("Use up to 500 scenes.");
    }
    String slug() {
        String s = Normalizer.normalize(title, Normalizer.Form.NFD).replaceAll("[^A-Za-z0-9]+","_");
        return s.substring(0, Math.min(26, s.length()));
    }
}
