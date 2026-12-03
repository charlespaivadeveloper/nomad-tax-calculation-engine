package tax.adapters.web;

import lombok.Builder;

@Builder
public record DivergenceDto(String field, String original, String replay) {}
