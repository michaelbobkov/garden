package dev.gardenui.api.api;

import dev.gardenui.api.api.Dtos.MeResponse;
import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class MeController {

  @GetMapping("/me")
  MeResponse me(Authentication authentication) {
    List<String> roles =
        authentication.getAuthorities().stream()
            .map(GrantedAuthority::getAuthority)
            .filter(a -> a.startsWith("ROLE_"))
            .map(a -> a.substring("ROLE_".length()))
            .sorted((a, b) -> a.equals("VIEWER") ? -1 : b.equals("VIEWER") ? 1 : a.compareTo(b))
            .toList();
    return new MeResponse(authentication.getName(), roles);
  }
}
