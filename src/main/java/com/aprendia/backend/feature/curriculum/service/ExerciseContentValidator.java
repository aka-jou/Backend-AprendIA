package com.aprendia.backend.feature.curriculum.service;

import com.aprendia.backend.feature.curriculum.entities.Layout;
import com.aprendia.backend.feature.curriculum.service.components.ComponentContentRules;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Valida el contenido de un ejercicio según la clase de layout de su reactivo:
 * - Layout clásico: reglas por código de plantilla (ExerciseConfigValidator), sin cambios.
 * - Layout por componentes: reglas por pieza y mecánica (ComponentContentRules), incluidas las
 *   imágenes HTTPS de un host permitido (app.media.allowed-hosts) con su descripción.
 */
@Component
public class ExerciseContentValidator {

    private final Set<String> allowedHosts;

    public ExerciseContentValidator(@Value("${app.media.allowed-hosts:images.it2id.cc}") String allowedHosts) {
        this.allowedHosts = Arrays.stream(allowedHosts.split(","))
                .map(String::trim)
                .filter(host -> !host.isEmpty())
                .collect(Collectors.toUnmodifiableSet());
    }

    /** @param position índice del ejercicio en exercises[] o null si es uno solo (rutas de /exercises). */
    public void validate(Layout layout, String instruction, Map<String, Object> config, Integer position) {
        if (!layout.isComponentBased()) {
            ExerciseConfigValidator.validate(layout, config, position);
            return;
        }
        String prefix = position == null ? "" : "exercises[" + position + "].";
        ComponentContentRules.validate(layout.getMechanic(), layout.getComponents(), instruction, config,
                prefix + "instruction", prefix + "config", allowedHosts);
    }
}
