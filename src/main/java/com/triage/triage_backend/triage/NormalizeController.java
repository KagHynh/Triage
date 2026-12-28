package com.triage.triage_backend.triage;

import java.util.List;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.triage.triage_backend.triage.TriageModel.Matched;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@RestController
@RequestMapping("/api/ai/normalize")

public class NormalizeController {

    public record NormalizeRequest(
            @NotBlank(message = "Phải nhập văn bản triệu chứng")
            @Size(max = 2000, message = "Văn bản tối đa 2000 ký tự") String text) { }

    public record NormalizeResult(String original, String normalized, List<Matched> symptoms) { }

    private final SymptomVocabulary vocabulary;

    public NormalizeController(SymptomVocabulary vocabulary) {
        this.vocabulary = vocabulary;
    }

    /** POST /api/ai/normalize : {"text": "Không sốt, đau ngực"} */
    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN','RECEPTIONIST','DOCTOR')")
    public NormalizeResult normalize(@Valid @RequestBody NormalizeRequest body) {
        String normalized = InputNormalizer.normalizePatientInput(body.text());
        return new NormalizeResult(body.text(), normalized,
                SymptomExtractor.extract(normalized, vocabulary.phraseIndex()));
    }
	
}
