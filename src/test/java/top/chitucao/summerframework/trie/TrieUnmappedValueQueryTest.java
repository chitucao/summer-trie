package top.chitucao.summerframework.trie;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.Function;

import org.junit.Test;

import top.chitucao.summerframework.trie.configuration.Configuration;
import top.chitucao.summerframework.trie.configuration.property.DictKeyType;
import top.chitucao.summerframework.trie.configuration.property.impl.AutoMappingProperty;
import top.chitucao.summerframework.trie.configuration.property.impl.OriginProperty;
import top.chitucao.summerframework.trie.dict.ArrayDict;
import top.chitucao.summerframework.trie.node.NodeType;
import top.chitucao.summerframework.trie.query.Criteria;

/**
 * 字典字段按"不在字典里的值"查询：eq 应查不到数据，in 应忽略该值，而不是退化为不过滤。
 * <p>
 * 场景：行程类型字段只有 OW 数据时查询 eq("RT")，修复前会返回全部 OW 数据。
 */
public class TrieUnmappedValueQueryTest {

    public static class Item {
        private final String tripType;
        private final long   id;

        public Item(String tripType, long id) {
            this.tripType = tripType;
            this.id = id;
        }

        public String getTripType() {
            return tripType;
        }

        public long getId() {
            return id;
        }
    }

    private Trie<Item> build(NodeType tripTypeNodeType) {
        Configuration cfg = new Configuration();

        AutoMappingProperty<Item, String> tripType = new AutoMappingProperty<>("tripType", DictKeyType.INT, tripTypeNodeType, new ArrayDict<>());
        tripType.setObject2FieldMapper(Item::getTripType);
        cfg.addProperty(tripType);

        OriginProperty<Item, Item> data = new OriginProperty<>("data", NodeType.ADAPTIVE_HASH);
        data.setObject2FieldMapper(Function.identity());
        cfg.addProperty(data);

        Trie<Item> trie = new MapTrie<>(cfg);
        for (int i = 0; i < 5; i++) {
            trie.insert(new Item("OW", i));
        }
        trie.insert(new Item("MT", 100));
        return trie;
    }

    private void assertUnmappedValueSemantics(NodeType nodeType) {
        Trie<Item> trie = build(nodeType);

        // 字典里存在的值：正常过滤
        assertEquals(5, trie.dataSearch(new Criteria().and("tripType").eq("OW")).size());

        // 字典里不存在的值：eq 查不到
        assertEquals(0, trie.dataSearch(new Criteria().and("tripType").eq("RT")).size());
        assertEquals(0, trie.count(new Criteria().and("tripType").eq("RT")));

        // in：不存在的值被忽略，全不存在时查不到
        assertEquals(0, trie.dataSearch(new Criteria().and("tripType").in(Collections.singletonList("RT"))).size());
        assertEquals(0, trie.dataSearch(new Criteria().and("tripType").in(Arrays.asList("RT", "XX"))).size());
        List<Item> owAndRt = trie.dataSearch(new Criteria().and("tripType").in(Arrays.asList("OW", "RT")));
        assertEquals(5, owAndRt.size());
        for (Item item : owAndRt) {
            assertEquals("OW", item.getTripType());
        }
        assertEquals(6, trie.dataSearch(new Criteria().and("tripType").in(Arrays.asList("OW", "MT", "RT"))).size());

        // in 空集合：保持原语义，不过滤
        assertEquals(6, trie.dataSearch(new Criteria().and("tripType").in(Collections.emptyList())).size());

        // ne / nin 不存在的值：什么都不排除
        assertEquals(6, trie.dataSearch(new Criteria().and("tripType").ne("RT")).size());
        assertEquals(6, trie.dataSearch(new Criteria().and("tripType").nin(Collections.singletonList("RT"))).size());
        assertTrue(trie.dataSearch(new Criteria().and("tripType").nin(Arrays.asList("RT", "MT"))).stream().allMatch(e -> "OW".equals(e.getTripType())));
    }

    @Test
    public void testUnmappedValue_hashNode() {
        assertUnmappedValueSemantics(NodeType.ADAPTIVE_HASH);
    }

    @Test
    public void testUnmappedValue_hashMapNode() {
        assertUnmappedValueSemantics(NodeType.HASH_MAP);
    }

    @Test
    public void testUnmappedValue_treeNode() {
        assertUnmappedValueSemantics(NodeType.TREE_MAP);
    }
}
