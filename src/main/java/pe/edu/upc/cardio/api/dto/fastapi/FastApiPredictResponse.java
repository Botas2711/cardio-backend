package pe.edu.upc.cardio.api.dto.fastapi;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FastApiPredictResponse {

    @JsonProperty("nivel_riesgo")
    private String nivelRiesgo;

    @JsonProperty("score_riesgo")
    @com.fasterxml.jackson.annotation.JsonAlias({"probabilidad", "score_riesgo"})
    private Double scoreRiesgo;

    @JsonProperty("explicacion_shap")
    private Object explicacionShap;

    @JsonProperty("es_ruido")
    private Boolean esRuido;

    public String getExplicacionShap() {
        if (explicacionShap == null) {
            return "{}";
        }
        if (explicacionShap instanceof String s) {
            return s;
        }
        try {
            return new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(explicacionShap);
        } catch (Exception e) {
            return explicacionShap.toString();
        }
    }
}
