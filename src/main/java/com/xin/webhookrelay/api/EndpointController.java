package com.xin.webhookrelay.api;

import com.xin.webhookrelay.domain.Endpoint;
import com.xin.webhookrelay.service.EndpointService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/api/endpoints")
public class EndpointController {

    private final EndpointService service;

    public EndpointController(EndpointService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<EndpointResponse> create(@Valid @RequestBody CreateEndpointRequest request) {
        Endpoint saved = service.create(request);
        // 201 Created, with a Location header pointing at the new resource
        return ResponseEntity.created(URI.create("/api/endpoints/" + saved.getId()))
                .body(EndpointResponse.from(saved));
    }

    @GetMapping
    public List<EndpointResponse> list() {
        return service.listAll().stream().map(EndpointResponse::from).toList();
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deactivate(@PathVariable Long id) {
        service.deactivate(id);
        return ResponseEntity.noContent().build(); // 204
    }
}