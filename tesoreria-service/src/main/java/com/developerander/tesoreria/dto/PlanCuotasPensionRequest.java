package com.developerander.tesoreria.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
public class PlanCuotasPensionRequest {

    @NotBlank
    private String idEstudiante;

    @NotNull
    @Positive
    private Integer anioLectivo;

    @NotNull
    @Min(1)
    @Max(12)
    private Integer cantidadCuotas;

    @NotNull
    @DecimalMin("0.01")
    @Digits(integer = 8, fraction = 2)
    private BigDecimal montoPorCuota;

    @NotNull
    private LocalDate primeraFechaVencimiento;
}
