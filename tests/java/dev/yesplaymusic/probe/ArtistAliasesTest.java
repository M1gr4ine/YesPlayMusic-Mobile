package dev.yesplaymusic.probe;

import static dev.yesplaymusic.probe.Check.that;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.json.JSONArray;
import org.json.JSONObject;

/** Checks alias deduplication and the attribution of names to individual artists. */
final class ArtistAliasesTest {
    private ArtistAliasesTest() {}

    static void run() throws Exception {
        JSONArray artists = new JSONArray().put(new JSONObject().put("name", "サカナクション")
                .put("alias", new JSONArray().put("Sakanaction"))
                .put("alia", new JSONArray().put("SAKANACTION"))
                .put("tns", new JSONArray().put("鱼韵"))
                .put("trans", "Fish Rhyme"));
        that(ArtistAliases.fromArtists(artists).equals(Arrays.asList("Sakanaction", "鱼韵", "Fish Rhyme")),
                "alternate names are unique across fields in first-seen order");

        JSONArray raw = new JSONArray().put("SAKANACTION").put(" Fish Rhyme ").put("fish rhyme").put(42);
        that(ArtistAliases.fromAliasArray(raw, "Sakanaction").equals(Collections.singletonList("Fish Rhyme")),
                "persisted alias arrays omit the canonical name and duplicates");
        for (String field : Arrays.asList("alias", "alia", "tns", "trans", "transNames")) {
            for (Object aliases : Arrays.asList(raw, " Fish Rhyme ")) {
                JSONArray source = new JSONArray().put(new JSONObject().put("name", "Sakanaction").put(field, aliases));
                that(ArtistAliases.fromArtists(source).equals(Collections.singletonList("Fish Rhyme"))
                                && ArtistAliases.membersFromArtists(source).get(0).aliases.equals(Collections.singletonList("Fish Rhyme")),
                        "track and member aliases keep one trimmed alternate name: " + field);
            }
        }

        JSONArray qqSingers = new JSONArray()
                .put(new JSONObject().put("mid", "qqSym").put("name", "¥$"))
                .put(new JSONObject().put("mid", "artistMid").put("name", "Ye (侃爷)")
                        .put("alias", new JSONArray().put("Kanye West")))
                .put(new JSONObject().put("id", 0).put("name", "Ty Dolla $ign"));
        List<ArtistAliases.Member> parsed = ArtistAliases.membersFromArtists(qqSingers);
        List<String> names = Arrays.asList("¥$", "Ye (侃爷)", "Ty Dolla $ign");
        List<String> ids = Arrays.asList("qqSym", "artistMid", "");
        List<List<String>> aliases = Arrays.asList(Collections.emptyList(), Collections.singletonList("Kanye West"),
                Collections.emptyList());
        JSONArray encoded = ArtistAliases.membersToJson(parsed);
        for (List<ArtistAliases.Member> members : Arrays.asList(parsed, ArtistAliases.membersFromJson(encoded))) {
            that(members.size() == names.size(), "all credited members survive round trip");
            for (int i = 0; i < names.size(); i++) {
                ArtistAliases.Member member = members.get(i);
                that(member.name.equals(names.get(i)) && member.providerId.equals(ids.get(i))
                                && member.aliases.equals(aliases.get(i)),
                        "round trip preserves ordered member details at index " + i);
            }
        }
        that(!encoded.getJSONObject(2).has("providerId") && !encoded.getJSONObject(2).has("aliases"),
                "empty optional member fields stay absent");
    }
}
