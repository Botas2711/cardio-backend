package pe.edu.upc.cardio.api.dto.fastapi;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FastApiPredictRequest {

    @JsonProperty("heart_rate")
    private Integer pulsoPpm;

    @JsonProperty("age")
    private Integer edad;

    @JsonProperty("sex")
    private Integer sexo; // 1: Masculino, 0: Femenino

    @JsonProperty("bmi")
    private BigDecimal imc;

    @JsonProperty("peso_kg")
    private BigDecimal pesoKg;

    @JsonProperty("talla_cm")
    private Integer tallaCm;

    @JsonProperty("diabetes")
    private Boolean diabetes;

    @JsonProperty("family_history")
    private Boolean antecedentesCv;

    @JsonProperty("smoking")
    private Boolean tabaquismo;

    @JsonProperty("obesity")
    private Boolean obesidad;

    @JsonProperty("alcohol_consumption")
    private Boolean consumoAlcohol;

    @JsonProperty("hipertension")
    private Boolean hipertension;

    @JsonProperty("acv")
    private Boolean acv;

    @JsonProperty("senal_ppg_cruda")
    private String senalPpgCruda;
}
