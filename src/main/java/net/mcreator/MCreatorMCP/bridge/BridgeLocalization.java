package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.workspace.Workspace;

import javax.swing.SwingUtilities;
import java.lang.reflect.InvocationTargetException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

final class BridgeLocalization {

    private BridgeLocalization() {
    }

    static Map<String, Object> getLocalizations(Workspace workspace, String language)
            throws InvocationTargetException, InterruptedException {
        AtomicReference<Map<String, Object>> result = new AtomicReference<>();
        runOnEdt(() -> {
            Map<String, LinkedHashMap<String, String>> all = workspace.getLanguageMap();
            Map<String, LinkedHashMap<String, String>> snapshot = new LinkedHashMap<>();
            all.forEach((locale, entries) -> snapshot.put(locale, new LinkedHashMap<>(entries)));
            Map<String, Object> item = new LinkedHashMap<>();
            if (language == null || language.isBlank()) {
                int keyCount = snapshot.values().stream().mapToInt(Map::size).sum();
                item.put("languageCount", snapshot.size());
                item.put("keyCount", keyCount);
                item.put("localizations", snapshot);
            } else {
                String normalized = normalizeLanguage(language);
                String resolved = resolveExistingLanguage(snapshot, normalized);
                if (resolved == null) throw new IllegalArgumentException("Language not found: " + normalized);
                LinkedHashMap<String, String> entries = snapshot.get(resolved);
                item.put("language", resolved);
                item.put("entryCount", entries.size());
                item.put("localizations", entries);
            }
            result.set(item);
        });
        return result.get();
    }

    static Map<String, Object> addLanguage(Workspace workspace, String languageCode, String copyFrom)
            throws InvocationTargetException, InterruptedException {
        String language = normalizeLanguage(languageCode);
        if (!isSupportedLocale(language)) {
            throw new IllegalArgumentException("Unsupported locale: " + language);
        }
        String baseLanguage = copyFrom == null || copyFrom.isBlank() ? "en_us" : normalizeLanguage(copyFrom);
        AtomicReference<Map<String, Object>> result = new AtomicReference<>();
        runOnEdt(() -> {
            Map<String, LinkedHashMap<String, String>> all = workspace.getLanguageMap();
            String resolvedBaseLanguage = resolveExistingLanguage(all, baseLanguage);
            if (resolvedBaseLanguage == null) {
                throw new IllegalArgumentException("Copy-from language not found: " + baseLanguage);
            }
            LinkedHashMap<String, String> base = all.get(resolvedBaseLanguage);
            String existingLanguage = resolveExistingLanguage(all, language);
            boolean existed = existingLanguage != null;
            if (!existed) workspace.addLanguage(language, base);
            String resultLanguage = existed ? existingLanguage : language;
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("language", resultLanguage);
            item.put("created", !existed);
            item.put("alreadyExisted", existed);
            if (!existed) item.put("copiedFrom", resolvedBaseLanguage);
            item.put("entryCount", workspace.getLanguageMap().get(resultLanguage).size());
            result.set(item);
        });
        return result.get();
    }

    static Map<String, Object> setLocalization(Workspace workspace, String key, String value, String language)
            throws InvocationTargetException, InterruptedException {
        if (key == null || key.isBlank()) throw new IllegalArgumentException("key must not be empty");
        if (value == null) throw new IllegalArgumentException("value must not be null");
        String normalizedLanguage = language == null || language.isBlank() ? null : normalizeLanguage(language);
        AtomicReference<Map<String, Object>> result = new AtomicReference<>();
        runOnEdt(() -> {
            Map<String, LinkedHashMap<String, String>> all = workspace.getLanguageMap();
            boolean canonicalDefault = normalizedLanguage == null || "en_us".equals(normalizedLanguage);
            if (canonicalDefault) {
                if (!all.containsKey("en_us")) throw new IllegalStateException("Default en_us localization is missing");
                workspace.setLocalization(key, value);
            }
            String resultLanguage = canonicalDefault ? "en_us" : normalizedLanguage;
            if (!canonicalDefault) {
                String resolvedLanguage = resolveExistingLanguage(all, normalizedLanguage);
                if (resolvedLanguage == null) {
                    throw new IllegalArgumentException("Language not found: " + normalizedLanguage);
                }
                LinkedHashMap<String, String> existing = all.get(resolvedLanguage);
                LinkedHashMap<String, String> updated = new LinkedHashMap<>(existing);
                updated.put(key, value);
                workspace.updateLanguage(resolvedLanguage, updated);
                resultLanguage = resolvedLanguage;
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("key", key);
            item.put("value", value);
            item.put("language", resultLanguage);
            item.put("canonicalDefault", canonicalDefault);
            item.put("languageCount", workspace.getLanguageMap().size());
            result.set(item);
        });
        return result.get();
    }

    private static String normalizeLanguage(String language) {
        if (language == null || language.isBlank()) throw new IllegalArgumentException("language must not be empty");
        return language.trim().replace('-', '_').toLowerCase(Locale.ROOT);
    }

    static String resolveExistingLanguage(Map<String, ?> languages, String normalizedLanguage) {
        if (languages.containsKey(normalizedLanguage)) {
            return normalizedLanguage;
        }
        String match = null;
        for (String key : languages.keySet()) {
            if (key != null && !key.isBlank() && normalizeLanguage(key).equals(normalizedLanguage)) {
                if (match != null && !match.equals(key)) {
                    throw new IllegalStateException("Ambiguous legacy locale variants for: " + normalizedLanguage);
                }
                match = key;
            }
        }
        return match;
    }

    private static boolean isSupportedLocale(String language) {
        Set<String> countries = new HashSet<>(Arrays.asList(Locale.getISOCountries()));
        for (Locale locale : Locale.getAvailableLocales()) {
            if (countries.contains(locale.getCountry())) {
                String key = locale.getLanguage().toLowerCase(Locale.ENGLISH) + "_"
                        + locale.getCountry().toLowerCase(Locale.ENGLISH);
                if (key.equals(language)) return true;
            }
        }
        return false;
    }

    private static void runOnEdt(Runnable runnable) throws InvocationTargetException, InterruptedException {
        if (SwingUtilities.isEventDispatchThread()) {
            runnable.run();
            return;
        }
        AtomicReference<RuntimeException> failure = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> {
            try {
                runnable.run();
            } catch (RuntimeException e) {
                failure.set(e);
            }
        });
        if (failure.get() != null) throw failure.get();
    }
}
