package com.educore.lms.course;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import jakarta.validation.constraints.NotEmpty;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

@JsonDeserialize(using = ModuleReorderRequest.Deserializer.class)
public record ModuleReorderRequest(
        @NotEmpty(message = "Module IDs list cannot be empty")
        List<Long> moduleIds
) {

    public static class Deserializer extends JsonDeserializer<ModuleReorderRequest> {
        @Override
        public ModuleReorderRequest deserialize(JsonParser p, DeserializationContext ctxt) throws IOException {
            JsonNode node = p.getCodec().readTree(p);
            List<Long> ids = new ArrayList<>();

            if (node.isArray()) {
                for (JsonNode element : node) {
                    ids.add(element.asLong());
                }
            } else if (node.isObject() && node.has("moduleIds")) {
                JsonNode arrayNode = node.get("moduleIds");
                if (arrayNode.isArray()) {
                    for (JsonNode element : arrayNode) {
                        ids.add(element.asLong());
                    }
                }
            }

            return new ModuleReorderRequest(ids);
        }
    }
}
