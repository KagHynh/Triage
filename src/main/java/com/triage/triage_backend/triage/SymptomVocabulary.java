package com.triage.triage_backend.triage;

import com.triage.triage_backend.triage.TriageModel.Term;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.stereotype.Component;

@Component
public class SymptomVocabulary {
	
	private final JdbcTemplate jdbc;
	public SymptomVocabulary(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Map<String, Term> phraseIndex() {
        List<Term> terms = jdbc.query(
                "SELECT id, code, name_vi FROM symptom_terms WHERE is_active = TRUE ORDER BY id",
                (rs, n) -> new Term(rs.getLong("id"), rs.getString("code"), rs.getString("name_vi")));

        Map<Long, Term> byId = new HashMap<>();
        Map<String, Term> index = new LinkedHashMap<>();
        for (Term t : terms) {
            byId.put(t.id(), t);
            put(index, t.nameVi(), t);
        }
        jdbc.query("SELECT term_id, synonym FROM symptom_synonyms", (RowCallbackHandler) rs -> {
            Term t = byId.get(rs.getLong("term_id"));
            if (t != null) put(index, rs.getString("synonym"), t);
        });
        return index;
    }

    private static void put(Map<String, Term> index, String raw, Term term) {
        String phrase = InputNormalizer.normalizePatientInput(raw);
        if (!phrase.isBlank()) index.putIfAbsent(phrase, term);
    }
}
