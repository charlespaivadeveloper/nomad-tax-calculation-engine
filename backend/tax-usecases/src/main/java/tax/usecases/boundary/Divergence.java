package tax.usecases.boundary;

import lombok.Builder;

import java.util.Objects;

@Builder
public record Divergence(String field, String original, String replay) {
    public Divergence {
        Objects.requireNonNull(field,    "field must not be null");
        Objects.requireNonNull(original, "original must not be null");
        Objects.requireNonNull(replay,   "replay must not be null");
    }
}
