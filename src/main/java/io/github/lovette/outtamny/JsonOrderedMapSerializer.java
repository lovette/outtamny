package io.github.lovette.outtamny;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ser.std.StdSerializer;
import tools.jackson.databind.type.TypeFactory;

/**
 * Used by 'JsonMapper.Builder' to serialize a Map<String, Object> with only the keys and in the order specified.
 * The default is to output all the keys in the Map in whatever order the Map has them.
 */
public class JsonOrderedMapSerializer extends StdSerializer<Map<String, Object>> {
    private final List<String> orderedKeys;

    public JsonOrderedMapSerializer(Collection<String> orderedKeys) {
        super(TypeFactory.createDefaultInstance().constructMapType(Map.class, String.class, Object.class));
        this.orderedKeys = List.copyOf(orderedKeys);
    }

    @Override
    @SuppressFBWarnings("MUI_CONTAINSKEY_BEFORE_GET")
    public void serialize(Map<String, Object> map, JsonGenerator gen, SerializationContext provider) {
        gen.writeStartObject();

        for (String key : orderedKeys) {
            if (map.containsKey(key)) {
                gen.writePOJOProperty(key, map.get(key));
            }
        }
        gen.writeEndObject();
    }
}
