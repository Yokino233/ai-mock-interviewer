package com.softlab.interviewer.service.knowledge;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.softlab.interviewer.model.RagChunk;
import com.softlab.interviewer.service.llm.DashScopeLlmService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class RagRetrievalTest {
    @TempDir Path dir;
    final ObjectMapper json = new ObjectMapper();

    static class Vectors extends DashScopeLlmService {
        String model = "test-1";
        int computed;
        boolean offline;
        @Override public String embeddingModelName(){return model;}
        @Override public boolean isConfigured(){return true;}
        @Override public Optional<List<Double>> embed(String text){
            if(offline) return Optional.empty();
            if(!text.equals("probe")) computed++;
            return Optional.of(List.of(1.0,0.0));
        }
    }

    KnowledgeBaseService knowledge(String content)throws Exception{
        Files.createDirectories(dir.resolve("java-backend"));
        Files.writeString(dir.resolve("java-backend/topic.md"),content);
        var kb=new KnowledgeBaseService(json);
        ReflectionTestUtils.setField(kb,"configuredDir",dir.toString());
        kb.reload();
        return kb;
    }

    @Test void crlfHeadingsKeepShortSectionsAndNestedHeadings(){
        var chunks=KnowledgeBaseService.splitMarkdownToChunks("role","doc","# 标题\r\n\r\n## 一\r\n甲\r\n## 二\r\n### 细节\r\n乙");
        assertEquals(List.of("一","二"),chunks.stream().map(RagChunk::heading).toList());
        assertTrue(chunks.get(1).content().contains("### 细节"));
        assertNotEquals(chunks.get(0).id(),chunks.get(1).id());
    }

    @Test void preserveMeaningfulPrefaceAndPlainDocuments(){
        assertEquals(2,KnowledgeBaseService.splitMarkdownToChunks("r","d","# 标题\n有意义的导语\n## 正文\n短句").size());
        assertEquals(1,KnowledgeBaseService.splitMarkdownToChunks("r","d","短句").size());
        assertTrue(KnowledgeBaseService.splitMarkdownToChunks("r","d"," \n\t").isEmpty());
    }

    @Test void relevantLineAndRoleIsolationWhenEmbeddingFails()throws Exception{
        var kb=knowledge("## 事务\n"+"索引情况。".repeat(75)+"\n范围修改要考虑 Next-Key Lock 和间隙锁。");
        var api=new Vectors();api.offline=true;
        var engine=new RagRetrievalService(kb,api,json);
        var snippet=engine.retrieve("java-backend","Next-Key Lock",1).get(0).snippet();
        assertTrue(snippet.contains("间隙锁"));
        assertTrue(snippet.length()<=162);
        assertTrue(engine.retrieve("python-algorithm","Next-Key Lock",3).isEmpty());
        assertTrue(engine.retrieve("java-backend","  ",3).isEmpty());
        assertFalse(Files.exists(dir.resolve("vector-index/embeddings-cache-v2.json")));
    }

    @Test void invalidateOnChangeAndReuseOnRestartWithoutTrustingOldIds()throws Exception{
        var kb=knowledge("## 缓存\n版本 A");
        Files.createDirectories(dir.resolve("vector-index"));
        var legacy=dir.resolve("vector-index/embeddings-cache.json");
        String old="{\"java-backend/topic.md#sec-0\":[0,1]}";
        Files.writeString(legacy,old);
        var api=new Vectors();
        var engine=new RagRetrievalService(kb,api,json);
        engine.retrieve("java-backend","probe",1);
        assertEquals(1,api.computed);
        engine=new RagRetrievalService(kb,api,json);
        engine.retrieve("java-backend","probe",1);
        assertEquals(1,api.computed);
        Files.writeString(dir.resolve("java-backend/topic.md"),"## 缓存\n版本 B");
        kb.reload();
        engine.retrieve("java-backend","probe",1);
        assertEquals(2,api.computed);
        api.model="test-2";
        engine.retrieve("java-backend","probe",1);
        assertEquals(3,api.computed);
        assertEquals(old,Files.readString(legacy));
    }

    @Test void retrievableEvidenceIsNotLimitedToFirstParagraph()throws Exception{
        var kb=knowledge("# 主题\n## 索引\n"+"结构。".repeat(80)+"\n## 锁\n间隙锁保护范围间隙。");
        var api=new Vectors();api.offline=true;
        var engine=new RagRetrievalService(kb,api,json);
        assertTrue(engine.retrieve("java-backend","间隙锁",1).get(0).snippet().contains("保护范围"));
    }
}
