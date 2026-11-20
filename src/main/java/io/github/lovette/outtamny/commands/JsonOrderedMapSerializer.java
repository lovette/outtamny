package io.github.lovette.outtamny.commands;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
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
    private final List<Map.Entry<String, String>> columnMapping;

    /**
     * Constructs a JsonOrderedMapSerializer with the specified (key -> header) column mapping.
     * The keys in the map will be serialized in the order specified by the column mapping.
     *
     * @param columnMapping a map specifying the order and names of the columns to serialize
     */
    public JsonOrderedMapSerializer(Map<String, String> columnMapping) {
        super(TypeFactory.createDefaultInstance().constructMapType(Map.class, String.class, Object.class));
        this.columnMapping = List.copyOf(columnMapping.entrySet());
    }

    /**
     * Constructs a JsonOrderedMapSerializer with the specified list of ordered columns.
     * The keys in the map will be serialized in the order specified by the list.
     *
     * @param orderedColumns a list specifying the order of the columns to serialize
     */
    public JsonOrderedMapSerializer(List<String> orderedColumns) {
        super(TypeFactory.createDefaultInstance().constructMapType(Map.class, String.class, Object.class));
        this.columnMapping =
                orderedColumns.stream().map(col -> Map.entry(col, col)).toList();
    }

    @Override
    @SuppressFBWarnings("MUI_CONTAINSKEY_BEFORE_GET")
    public void serialize(Map<String, Object> map, JsonGenerator gen, SerializationContext provider) {
        gen.writeStartObject();

        for (Map.Entry<String, String> col : columnMapping) {
            String key = col.getKey();
            if (map.containsKey(key)) {
                gen.writePOJOProperty(col.getValue(), map.get(key));
            }
        }

        gen.writeEndObject();
    }
}
