package com.relayproof.investigation.dto;

import com.relayproof.investigation.entity.InvestigationEntryType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateInvestigationEntryRequest(
        @NotNull
        InvestigationEntryType type,

        @NotBlank
        @Size(max = 20_000)
        String content,

        @Size(max = 20_000)
        String outcome
) {
    public CreateInvestigationEntryRequest {
        if (content != null) {
            content = content.trim();
        }
        if (outcome != null) {
            outcome = outcome.trim();
        }
    }
}
