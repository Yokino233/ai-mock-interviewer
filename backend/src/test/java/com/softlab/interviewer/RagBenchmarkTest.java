package com.softlab.interviewer;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.softlab.interviewer.model.RagChunk;
import com.softlab.interviewer.model.RagSourceDto;
import com.softlab.interviewer.service.knowledge.KnowledgeBaseService;
import com.softlab.interviewer.service.knowledge.RagRetrievalService;
import com.softlab.interviewer.service.llm.DashScopeLlmService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import static org.junit.jupiter.api.Assertions.*;

/** Explicit opt-in. No network or evaluation on a regular mvn test. */
@EnabledIfSystemProperty(named="rag.eval",matches="true")
class RagBenchmarkTest {
    static final String MODEL="text-embedding-v3";
    final ObjectMapper json = new ObjectMapper();
    @TempDir Path tmp;

    static class Replay extends DashScopeLlmService {
        final Map<String,List<Double>> embeddings=new LinkedHashMap<>();
        boolean active;
        @Override public boolean isConfigured(){return active;}
        @Override public Optional<List<Double>> embed(String text){
            return Optional.of(Objects.requireNonNull(embeddings.get(text),"missing frozen embedding"));
        }
    }

    @Test void evaluate() throws Exception {
        Path out = Path.of(System.getProperty("rag.out","target/evaluation"));
        Files.createDirectories(out);
        var roleNames=List.of("java-backend","web-frontend","python-algorithm");
        Path source=Path.of("../knowledge-base");
        Files.copy(source.resolve("rubrics.json"),tmp.resolve("rubrics.json"));
        for (String role:roleNames) {
            Files.createDirectory(tmp.resolve(role));
            try(var files=Files.list(source.resolve(role))){
                for(Path p:files.filter(x->x.toString().endsWith(".md")||x.endsWith("questions.json")).toList())
                    Files.copy(p,tmp.resolve(role).resolve(p.getFileName()));
            }
        }
        KnowledgeBaseService kb=new KnowledgeBaseService(json);
        ReflectionTestUtils.setField(kb,"configuredDir",tmp.toString());
        kb.reload();
        List<String[]> cases=Files.readAllLines(Path.of("src/test/resources/rag/cases.tsv")).stream()
            .map(x->x.split("\t")).toList();
        assertEquals(36,cases.size());
        for(String role:roleNames)assertEquals(12,cases.stream().filter(t->t[0].equals(role)).count());
        Replay replay=new Replay();
        ReflectionTestUtils.setField(replay,"embeddingModel",MODEL);
        var engine=new RagRetrievalService(kb,replay,json);
        json.writerWithDefaultPrettyPrinter().writeValue(out.resolve("sizes.json").toFile(),
            roleNames.stream().collect(java.util.stream.Collectors.toMap(r->r,r->kb.getChunksForRole(r).size())));
        score("lexical",cases,engine,kb,replay,out);
        if (!Boolean.getBoolean("rag.cloud")) return;
        Path bank=Path.of(System.getProperty("rag.bank","target/rag-eval-v3.json"));
        if(Files.exists(bank))replay.embeddings.putAll(json.readValue(bank.toFile(),new TypeReference<Map<String,List<Double>>>(){}));
        var live=new DashScopeLlmService();
        ReflectionTestUtils.setField(live,"apiKey",System.getenv("DASHSCOPE_API_KEY"));
        ReflectionTestUtils.setField(live,"embeddingModel",MODEL);
        List<String> texts=Stream.concat(cases.stream().map(x->x[1]),
            roleNames.stream().flatMap(r->kb.getChunksForRole(r).stream()).map(RagChunk::content)).distinct().toList();
        try {
            for(String text:texts){
                if(!replay.embeddings.containsKey(text)){
                    var value=live.embed(text);
                    if(value.isEmpty()){Thread.sleep(1200);value=live.embed(text);}
                    replay.embeddings.put(text,value.orElseThrow(()->new IllegalStateException("DashScope embedding unavailable")));
                }
                var v=replay.embeddings.get(text);
                assertEquals(1024,v.size());
                assertTrue(v.stream().allMatch(Double::isFinite)&&v.stream().anyMatch(x->x!=0));
            }
        }finally{json.writeValue(bank.toFile(),replay.embeddings);}
        replay.active=true;
        score("vector",cases,engine,kb,replay,out);
        score("hybrid",cases,engine,kb,replay,out);
    }
    private double cosine(List<Double> x,List<Double> y){
        double xx=0,yy=0,xy=0;
        for(int i=0;i<x.size();i++){double a=x.get(i),b=y.get(i);xx+=a*a;yy+=b*b;xy+=a*b;}
        return Math.max(0,xy/Math.sqrt(xx*yy));
    }
    private void score(String mode,List<String[]> cases,RagRetrievalService engine,KnowledgeBaseService kb,Replay replay,Path out)throws IOException{
        int one=0,three=0;
        List<Map<String,Object>> rows=new ArrayList<>();
        for(String[] c:cases){
            String role=c[0],query=c[1];
            Pattern evidence=Pattern.compile(c[2],Pattern.CASE_INSENSITIVE);
            List<RagSourceDto> hits;
            if("vector".equals(mode)){
                var q=replay.embeddings.get(query);
                hits=kb.getChunksForRole(role).stream().map(chunk->{
                    String snippet;
                    // The baseline formats snippets without the query.
                    if (org.springframework.util.ReflectionUtils.findMethod(
                            RagRetrievalService.class,"buildSnippet",String.class) != null) {
                        snippet=ReflectionTestUtils.invokeMethod(engine,"buildSnippet",chunk.content());
                    } else {
                        Set<String> tokens=ReflectionTestUtils.invokeMethod(engine,"tokenize",query);
                        snippet=ReflectionTestUtils.invokeMethod(engine,"buildSnippet",chunk.content(),tokens);
                    }
                    return new RagSourceDto(chunk.docName(),snippet,cosine(q,replay.embeddings.get(chunk.content())));
                }).sorted(Comparator.comparingDouble(RagSourceDto::score).reversed()).limit(3).toList();
            } else hits=engine.retrieve(role,query,3);
            int rank=0;
            for(int i=0;i<hits.size();i++){
                assertTrue(hits.get(i).docName().startsWith(role+"/"));
                if(evidence.matcher(hits.get(i).snippet()).find()&&rank==0)rank=i+1;
            }
            if(rank==1)one++;
            if(rank>0)three++;
            rows.add(Map.of("role",role,"query",query,"expectedPattern",c[2],"rank",rank,"hits",hits));
        }
        json.writerWithDefaultPrettyPrinter().writeValue(out.resolve(mode+".json").toFile(),rows);
        System.out.printf("RESULT %s top1=%d top3=%d total=%d%n",mode,one,three,cases.size());
    }
}
