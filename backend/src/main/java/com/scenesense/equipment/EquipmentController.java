package com.scenesense.equipment;

import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The caller's saved kits (PHASE-4-PLAN §6.2). Another user's kit is 404. */
@RestController
@RequestMapping("/api/v1/equipment")
public class EquipmentController {

  private final EquipmentService service;
  private final EquipmentResolver resolver;

  public EquipmentController(EquipmentService service, EquipmentResolver resolver) {
    this.service = service;
    this.resolver = resolver;
  }

  /** The caller's kits, oldest first. */
  @GetMapping
  public List<EquipmentResponse> list(@AuthenticationPrincipal Jwt jwt) {
    return service.list(jwt.getSubject()).stream().map(this::response).toList();
  }

  @PostMapping
  public ResponseEntity<EquipmentResponse> create(
      @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody EquipmentRequest request) {
    UserEquipment kit = service.create(jwt.getSubject(), request);
    return ResponseEntity.created(URI.create("/api/v1/equipment/" + kit.id())).body(response(kit));
  }

  @GetMapping("/{id}")
  public EquipmentResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable String id) {
    return response(service.get(jwt.getSubject(), id));
  }

  @PutMapping("/{id}")
  public EquipmentResponse replace(
      @AuthenticationPrincipal Jwt jwt,
      @PathVariable String id,
      @Valid @RequestBody EquipmentRequest request) {
    return response(service.replace(jwt.getSubject(), id, request));
  }

  @DeleteMapping("/{id}")
  public ResponseEntity<Void> delete(@AuthenticationPrincipal Jwt jwt, @PathVariable String id) {
    service.delete(jwt.getSubject(), id);
    return ResponseEntity.noContent().build();
  }

  @PutMapping("/{id}/default")
  public EquipmentResponse makeDefault(@AuthenticationPrincipal Jwt jwt, @PathVariable String id) {
    return response(service.makeDefault(jwt.getSubject(), id));
  }

  private EquipmentResponse response(UserEquipment kit) {
    return EquipmentResponse.from(kit, resolver);
  }
}
