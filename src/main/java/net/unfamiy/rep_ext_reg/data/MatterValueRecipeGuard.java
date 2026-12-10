package net.unfamiy.rep_ext_reg.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.ModifyRecipeJsonsEvent;

import java.util.Map;

/**
 * Runtime guard for {@code replication:matter_value} recipes whose input references an item tag
 * or item id that no loaded datapack/registry provides. Since 26.1 tag inputs are resolved
 * eagerly during decode, a missing tag logs "Couldn't parse data file" for each affected file.
 * This guard removes those entries from the raw JSON before decoding, keeping the log clean
 * when optional mods are absent. It covers both rep_ext_reg files and files shipped by the
 * Replication dependency, which cannot be fixed at source.
 */
public final class MatterValueRecipeGuard {

    private static final String MATTER_VALUE_TYPE = "replication:matter_value";

    private MatterValueRecipeGuard() {
    }

    public static void register(net.neoforged.bus.api.IEventBus gameBus) {
        gameBus.register(MatterValueRecipeGuard.class);
    }

    @SubscribeEvent
    public static void onModifyRecipeJsons(ModifyRecipeJsonsEvent event) {
        HolderGetter<Item> itemGetter = event.lookup(Registries.ITEM)
                .<HolderGetter<Item>>map(info -> info.getter())
                .orElse(null);
        if (itemGetter == null) return;

        var iterator = event.getRecipeJsons().entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<Identifier, JsonElement> entry = iterator.next();
            JsonElement json = entry.getValue();
            if (!json.isJsonObject()) continue;
            JsonObject obj = json.getAsJsonObject();
            if (!obj.has("type") || !obj.get("type").isJsonPrimitive()) continue;
            if (!MATTER_VALUE_TYPE.equals(obj.get("type").getAsString())) continue;

            JsonElement input = obj.get("input");
            if (input == null) continue;

            if (isTagInput(input)) {
                Identifier tagId = extractTagId(input);
                if (tagId != null) {
                    TagKey<Item> tagKey = TagKey.create(Registries.ITEM, tagId);
                    if (itemGetter.get(tagKey).isEmpty()) {
                        iterator.remove();
                    }
                }
            } else if (isItemInput(input)) {
                Identifier itemId = extractItemId(input);
                if (itemId != null && !BuiltInRegistries.ITEM.containsKey(itemId)) {
                    iterator.remove();
                }
            }
        }
    }

    private static boolean isTagInput(JsonElement input) {
        if (input.isJsonPrimitive()) {
            return input.getAsJsonPrimitive().isString() && input.getAsString().startsWith("#");
        }
        if (input.isJsonObject()) {
            return input.getAsJsonObject().has("tag");
        }
        return false;
    }

    private static boolean isItemInput(JsonElement input) {
        if (input.isJsonPrimitive()) {
            return input.getAsJsonPrimitive().isString() && !input.getAsString().startsWith("#");
        }
        if (input.isJsonObject()) {
            return input.getAsJsonObject().has("item");
        }
        return false;
    }

    private static Identifier extractTagId(JsonElement input) {
        if (input.isJsonPrimitive()) {
            return Identifier.tryParse(input.getAsString().substring(1));
        }
        JsonElement tag = input.getAsJsonObject().get("tag");
        if (tag != null && tag.isJsonPrimitive() && tag.getAsJsonPrimitive().isString()) {
            return Identifier.tryParse(tag.getAsString());
        }
        return null;
    }

    private static Identifier extractItemId(JsonElement input) {
        if (input.isJsonPrimitive()) {
            return Identifier.tryParse(input.getAsString());
        }
        JsonElement item = input.getAsJsonObject().get("item");
        if (item != null && item.isJsonPrimitive() && item.getAsJsonPrimitive().isString()) {
            return Identifier.tryParse(item.getAsString());
        }
        return null;
    }
}
