package com.scenesense.common.web;

import com.scenesense.common.error.ErrorCode;
import com.scenesense.common.error.ProblemDetailWriter;
import com.scenesense.common.error.ProblemDetails;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Accepts {@code /api} requests only from the trusted reverse proxy, and takes the client address
 * from the header the proxy sets ({@link TrustedProxyProperties}). Health and info endpoints stay
 * open, because the hosting platform calls them directly.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 5)
public class TrustedProxyFilter extends OncePerRequestFilter {

  private static final Logger log = LoggerFactory.getLogger(TrustedProxyFilter.class);

  /** Characters an IP literal can contain; anything else is never passed to InetAddress. */
  private static final Pattern IP_CHARACTERS = Pattern.compile("[0-9A-Fa-f:.]{2,45}");

  private static final Pattern IPV4 =
      Pattern.compile(
          "((25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)\\.){3}(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)");

  private final TrustedProxyProperties properties;
  private final byte[] secret;
  private final ProblemDetails problemDetails;
  private final ProblemDetailWriter writer;

  public TrustedProxyFilter(
      TrustedProxyProperties properties,
      ProblemDetails problemDetails,
      ProblemDetailWriter writer) {
    this.properties = properties;
    this.secret = properties.secret().getBytes(StandardCharsets.UTF_8);
    this.problemDetails = problemDetails;
    this.writer = writer;
  }

  @Override
  protected boolean shouldNotFilter(HttpServletRequest request) {
    return !properties.enabled() || request.getRequestURI().startsWith("/actuator/");
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    String presented = request.getHeader(properties.secretHeader());
    if (presented == null
        || !MessageDigest.isEqual(presented.getBytes(StandardCharsets.UTF_8), secret)) {
      writer.write(
          response,
          problemDetails.create(
              ErrorCode.ACCESS_DENIED,
              "Requests must come through the SceneSense web app.",
              request.getRequestURI()));
      return;
    }
    String clientIp = clientIp(request.getHeader(properties.clientIpHeader()));
    if (log.isDebugEnabled()) {
      // For checking a deployment: which header carries the visitor's address. Debug only.
      log.debug(
          "Trusted proxy request: using {}; x-real-ip={}, x-vercel-forwarded-for={}, x-forwarded-for={}, connection={}",
          clientIp,
          request.getHeader("x-real-ip"),
          request.getHeader("x-vercel-forwarded-for"),
          request.getHeader("x-forwarded-for"),
          request.getRemoteAddr());
    }
    chain.doFilter(
        clientIp == null ? request : new ClientAddressRequest(request, clientIp), response);
  }

  /** The first address in the header when it is a valid IP literal, otherwise null. */
  static String clientIp(String header) {
    if (header == null) {
      return null;
    }
    String first = header.split(",", 2)[0].strip();
    if (!IP_CHARACTERS.matcher(first).matches()) {
      return null;
    }
    if (!first.contains(":") && !IPV4.matcher(first).matches()) {
      return null;
    }
    try {
      // A literal never triggers a DNS lookup; the patterns above guarantee a literal.
      return InetAddress.getByName(first).getHostAddress();
    } catch (UnknownHostException e) {
      return null;
    }
  }

  private static final class ClientAddressRequest extends HttpServletRequestWrapper {
    private final String address;

    ClientAddressRequest(HttpServletRequest request, String address) {
      super(request);
      this.address = address;
    }

    @Override
    public String getRemoteAddr() {
      return address;
    }

    @Override
    public String getRemoteHost() {
      return address;
    }
  }
}
