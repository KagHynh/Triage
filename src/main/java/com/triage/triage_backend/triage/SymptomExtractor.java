package com.triage.triage_backend.triage;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import com.triage.triage_backend.triage.TriageModel.Matched;
import com.triage.triage_backend.triage.TriageModel.Term;

/*NGHIEP VU : Tim cac trieu chung trong van ban da chuan hoa  va dua ve thuat ngu chuan 
 * gom 2 pha : Pha 1 : tim cac cum tu dai va cum tu da khop duoc ngan cah = dau | 
 * 			   Pha 2 : tim cac cum tu phu dinh va xem xet vd : kh dau dau co  sot --> khong dau dau  
 * LUU Y :cách tối đa 2 từ và KHÔNG bị ngăn bởi ranh giới '|' (dấu câu, "nhưng",hoặc một triệu chứng khác đã được che). 
 * */

public final class SymptomExtractor {

    private static final Pattern NEGATION =
            Pattern.compile("(?:^|\\s)(?:khong|chua|het|ko)(?:\\s+[^\\s|]+){0,2}\\s*$");

    private record Found(int index, String phrase) { }

    private SymptomExtractor() { }

    /** normalized phải là kết quả của InputNormalizer; phraseIndex: cụm đã chuẩn hóa -> thuật ngữ. */
    public static List<Matched> extract(String normalized, Map<String, Term> phraseIndex) {
        if (normalized == null || normalized.isBlank()) return List.of();

        List<String> phrases = new ArrayList<>(phraseIndex.keySet());
        phrases.sort((a, b) -> b.length() - a.length());

        // ---- Pha 1: tìm và che các cụm (dài trước)
        StringBuilder text = new StringBuilder(" " + normalized + " ");
        List<Found> found = new ArrayList<>();
        for (String p : phrases) {
            String needle = " " + p + " ";
            int from = 0;
            int idx;
            while ((idx = text.indexOf(needle, from)) >= 0) {
                found.add(new Found(idx, p));
                for (int i = idx + 1; i < idx + 1 + p.length(); i++) {
                    text.setCharAt(i, '|');
                }
                from = idx + 1 + p.length();
            }
        }

        // ---- Pha 2: xét phủ định trên văn bản đã che hết, theo thứ tự xuất hiện
        found.sort(Comparator.comparingInt(Found::index));
        List<Matched> out = new ArrayList<>();
        for (Found f : found) {
            String window = text.substring(Math.max(0, f.index() - 40), f.index() + 1);
            boolean negated = NEGATION.matcher(window).find();
            Term t = phraseIndex.get(f.phrase());
            boolean duplicate = out.stream()
                    .anyMatch(m -> m.code().equals(t.code()) && m.negated() == negated);
            if (!duplicate) {
                out.add(new Matched(t.code(), t.nameVi(), f.phrase(), negated));
            }
        }
        return out;
    }
}