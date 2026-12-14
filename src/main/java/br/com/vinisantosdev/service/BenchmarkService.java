package br.com.vinisantosdev.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import java.net.URI;
import java.net.http.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.*;

@Service
public class BenchmarkService {
    public record Point(String date,double value) {}
    public record Series(String source,String unit,List<Point> points,String error) {}
    public record Result(String consultedAt,Map<String,Series> series) {}
    private record Cached(Instant expires,Result value) {}
    private final HttpClient client;
    private final ObjectMapper mapper;
    private final Clock clock;
    private final Map<LocalDate,Cached> cache=new ConcurrentHashMap<>();
    public BenchmarkService(HttpClient client,ObjectMapper mapper,Clock clock) { this.client=client;this.mapper=mapper;this.clock=clock; }
    public synchronized Result load(LocalDate from) {
        LocalDate to=LocalDate.now(clock.withZone(ZoneId.of("America/Sao_Paulo")));
        if(from.isAfter(to)||from.isBefore(to.minusYears(10).plusDays(8))) throw new br.com.vinisantosdev.resource.ApiException(400,"PERIODO_INVALIDO","Consulte um período de até dez anos, sem datas futuras.");
        LocalDate start=from.minusDays(7);
        Cached existing=cache.get(start);
        if(existing!=null && existing.expires.isAfter(clock.instant())) return existing.value;
        DateTimeFormatter fmt=DateTimeFormatter.ofPattern("dd/MM/yyyy");
        String range="?formato=json&dataInicial="+start.format(fmt)+"&dataFinal="+to.format(fmt);
        Map<String,String> urls=Map.of("cdi","https://api.bcb.gov.br/dados/serie/bcdata.sgs.12/dados"+range,"fx","https://api.bcb.gov.br/dados/serie/bcdata.sgs.1/dados"+range,"sp500","https://fred.stlouisfed.org/graph/fredgraph.csv?id=SP500&cosd="+start+"&coed="+to,"btc","https://letabuild.com/btc/data/market.json");
        Map<String,CompletableFuture<Series>> tasks=new LinkedHashMap<>();
        urls.forEach((name,url)->{
            var req=HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(8)).header("User-Agent","Bitfolio/0.2").GET().build();
            tasks.put(name,client.sendAsync(req,HttpResponse.BodyHandlers.ofString()).handle((r,e)->{
                String source=name.equals("sp500")?"S&P Dow Jones Indices via FRED":name.equals("btc")?"Leta · histórico BTC/USD":"Banco Central · SGS "+(name.equals("cdi")?"12":"1");
                String unit=name.equals("cdi")?"% ao dia":name.equals("fx")?"BRL/USD":name.equals("btc")?"USD/BTC":"pontos · sem dividendos";
                try {
                    if(e!=null||r.statusCode()!=200||r.body().length()>2_000_000) throw new IllegalStateException();
                    List<Point> points=parse(name,r.body(),mapper,start,to);
                    if(points.isEmpty()) throw new IllegalStateException();
                    return new Series(source,unit,points,null);
                } catch(Exception ignored) { return new Series(source,unit,List.of(),"Fonte indisponível ou sem dados válidos. Não foi usado valor substituto."); }
            }));
        });
        Map<String,Series> series=new LinkedHashMap<>();tasks.forEach((k,v)->series.put(k,v.join()));
        Result result=new Result(clock.instant().toString(),series);
        cache.entrySet().removeIf(e->!e.getValue().expires.isAfter(clock.instant()));
        if(cache.size()>=24)cache.clear();
        boolean complete=series.values().stream().allMatch(s->s.error()==null);
        cache.put(start,new Cached(clock.instant().plusSeconds(complete?1800:60),result));
        return result;
    }
    public static List<Point> parse(String kind,String body,ObjectMapper mapper,LocalDate from,LocalDate to) throws Exception {
        TreeMap<String,Double> rows=new TreeMap<>();
        if(kind.equals("sp500")) {
            String[] lines=body.strip().split("\\R");
            if(lines.length<2||!lines[0].contains("SP500")) throw new IllegalArgumentException();
            for(int i=1;i<lines.length;i++){String[] cells=lines[i].split(",");if(cells.length==2&&!cells[1].equals(".")&&!cells[1].isBlank()) add(rows,LocalDate.parse(cells[0]),Double.parseDouble(cells[1]),from,to,false);}
        } else if(kind.equals("btc")) {
            for(var row:mapper.readTree(body).path("price")) add(rows,LocalDate.parse(row.get(0).asText()),row.get(1).asDouble(Double.NaN),from,to,false);
        } else {
            var list=mapper.readTree(body);if(!list.isArray()) throw new IllegalArgumentException();
            for(var row:list) add(rows,LocalDate.parse(row.path("data").asText(),DateTimeFormatter.ofPattern("dd/MM/yyyy")),Double.parseDouble(row.path("valor").asText().replace(',','.')),from,to,kind.equals("cdi"));
        }
        return rows.entrySet().stream().map(e->new Point(e.getKey(),e.getValue())).toList();
    }
    private static void add(Map<String,Double> rows,LocalDate date,double value,LocalDate from,LocalDate to,boolean rate) {
        if(date.isBefore(from)||date.isAfter(to))return;
        if(!Double.isFinite(value)||(rate?(value<0||value>10):(value<=0||value>1_000_000_000)))throw new IllegalArgumentException();
        rows.put(date.toString(),value);
    }
}
