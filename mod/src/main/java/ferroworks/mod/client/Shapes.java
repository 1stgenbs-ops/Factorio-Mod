package ferroworks.mod.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import ferroworks.mod.Ferroworks;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/** The shapes of enemies. The asset script writes them together with their pictures, so that both fit. */
final class Shapes {
    private Shapes() {}

    static LayerDefinition load(String name) {
        JsonObject json;
        try (InputStream in = Shapes.class.getResourceAsStream("/assets/" + Ferroworks.ID + "/shapes/" + name + ".json")) {
            json = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        MeshDefinition mesh = new MeshDefinition();
        // A part always stands after the one that it hangs on.
        Map<String, PartDefinition> parts = new HashMap<>();
        for (JsonElement e : json.getAsJsonArray("parts")) {
            JsonObject part = e.getAsJsonObject();
            CubeListBuilder boxes = CubeListBuilder.create();
            for (JsonElement b : part.getAsJsonArray("boxes")) {
                JsonObject box = b.getAsJsonObject();
                float[] from = floats(box, "from"), size = floats(box, "size"), uv = floats(box, "uv");
                boxes.texOffs((int) uv[0], (int) uv[1]).addBox(from[0], from[1], from[2], size[0], size[1], size[2]);
            }
            float[] pivot = floats(part, "pivot"), turn = floats(part, "turn");
            PartDefinition parent = part.get("parent").isJsonNull() ? mesh.getRoot() : parts.get(part.get("parent").getAsString());
            String id = part.get("name").getAsString();
            parts.put(id, parent.addOrReplaceChild(id, boxes, PartPose.offsetAndRotation(pivot[0], pivot[1], pivot[2], turn[0], turn[1], turn[2])));
        }
        return LayerDefinition.create(mesh, json.get("width").getAsInt(), json.get("height").getAsInt());
    }

    private static float[] floats(JsonObject o, String key) {
        JsonArray a = o.getAsJsonArray(key);
        float[] f = new float[a.size()];
        for (int i = 0; i < f.length; i++) f[i] = a.get(i).getAsFloat();
        return f;
    }
}
