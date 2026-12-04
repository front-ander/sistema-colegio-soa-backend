package com.developerander.tesoreria.dto;

import jakarta.validation.constraints.NotBlank;

public record PagoDemoLinkRequest(@NotBlank String token) {
}
