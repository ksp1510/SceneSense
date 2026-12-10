package testendpoints;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoints that exist only to exercise error paths. Kept outside {@code com.scenesense} so that
 * component scanning never picks them up; tests opt in with {@code @Import}.
 */
@RestController
public class ErrorTestEndpoints {

  @GetMapping("/test/admin-only")
  @PreAuthorize("hasRole('ADMIN')")
  public String adminOnly() {
    return "ok";
  }

  @GetMapping("/test/boom")
  public String boom() {
    throw new IllegalStateException("secret internal detail");
  }
}
