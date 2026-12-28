package com.triage.triage_backend.triage;

import java.text.Normalizer;
import java.util.Locale;

public final class InputNormalizer {

	
/* 1. chữ thường, đổi đ -> d
	 *  2. bỏ dấu tiếng Việt (tách ký tự gốc và dấu, rồi bỏ dấu)
	 *  3. dấu câu (, ; . ! ? xuống dòng) và liên từ đối lập ("nhưng", "mà") đổi thành ranh giới mệnh đề "|"
	 *     để phủ định không "lan" sang mệnh đề sau: "không sốt, đau ngực" -> "khong sot | dau nguc"
	 *  4. ký tự lạ thành khoảng trắng, gộp khoảng trắng thừa
	 */
    private InputNormalizer() { }

    public static String normalizePatientInput(String raw) {
        if (raw == null) return "";
        String s = raw.toLowerCase(Locale.ROOT).replace('đ', 'd');
        s = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        s = s.replaceAll("[,;.!?\\n\\r]+", " | ");
        s = s.replaceAll("[^a-z0-9|]+", " ");
        s = s.replaceAll("\\b(nhung|ma)\\b", " | ");
        return s.replaceAll("\\s+", " ").trim();
    }
   }
