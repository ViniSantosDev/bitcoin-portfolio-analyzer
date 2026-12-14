package br.com.vinisantosdev.resource;
import br.com.vinisantosdev.service.BenchmarkService;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;
@RestController
@RequestMapping("/api/benchmarks")
public class BenchmarkController {
    private final BenchmarkService service;
    public BenchmarkController(BenchmarkService service){this.service=service;}
    @GetMapping
    public BenchmarkService.Result get(@RequestParam LocalDate from){return service.load(from);}
}
