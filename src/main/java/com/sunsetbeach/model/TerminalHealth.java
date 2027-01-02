package com.sunsetbeach.model;

import java.net.URI;
import java.util.Objects;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.openapitools.jackson.nullable.JsonNullable;
import java.time.OffsetDateTime;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;


import java.util.*;
import jakarta.annotation.Generated;

/**
 * TerminalHealth
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public class TerminalHealth {

  private Boolean healthy;

  private Boolean noActiveTerminal;

  @Valid
  private List<String> silentTerminals = new ArrayList<>();

  public TerminalHealth() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public TerminalHealth(Boolean healthy, Boolean noActiveTerminal, List<String> silentTerminals) {
    this.healthy = healthy;
    this.noActiveTerminal = noActiveTerminal;
    this.silentTerminals = silentTerminals;
  }

  public TerminalHealth healthy(Boolean healthy) {
    this.healthy = healthy;
    return this;
  }

  /**
   * At least one active terminal, and none of them silent.
   * @return healthy
   */
  @NotNull 
  @JsonProperty("healthy")
  public Boolean getHealthy() {
    return healthy;
  }

  public void setHealthy(Boolean healthy) {
    this.healthy = healthy;
  }

  public TerminalHealth noActiveTerminal(Boolean noActiveTerminal) {
    this.noActiveTerminal = noActiveTerminal;
    return this;
  }

  /**
   * Get noActiveTerminal
   * @return noActiveTerminal
   */
  @NotNull 
  @JsonProperty("noActiveTerminal")
  public Boolean getNoActiveTerminal() {
    return noActiveTerminal;
  }

  public void setNoActiveTerminal(Boolean noActiveTerminal) {
    this.noActiveTerminal = noActiveTerminal;
  }

  public TerminalHealth silentTerminals(List<String> silentTerminals) {
    this.silentTerminals = silentTerminals;
    return this;
  }

  public TerminalHealth addSilentTerminalsItem(String silentTerminalsItem) {
    if (this.silentTerminals == null) {
      this.silentTerminals = new ArrayList<>();
    }
    this.silentTerminals.add(silentTerminalsItem);
    return this;
  }

  /**
   * Names of the active terminals that do not answer.
   * @return silentTerminals
   */
  @NotNull 
  @JsonProperty("silentTerminals")
  public List<String> getSilentTerminals() {
    return silentTerminals;
  }

  public void setSilentTerminals(List<String> silentTerminals) {
    this.silentTerminals = silentTerminals;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    TerminalHealth terminalHealth = (TerminalHealth) o;
    return Objects.equals(this.healthy, terminalHealth.healthy) &&
        Objects.equals(this.noActiveTerminal, terminalHealth.noActiveTerminal) &&
        Objects.equals(this.silentTerminals, terminalHealth.silentTerminals);
  }

  @Override
  public int hashCode() {
    return Objects.hash(healthy, noActiveTerminal, silentTerminals);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class TerminalHealth {\n");
    sb.append("    healthy: ").append(toIndentedString(healthy)).append("\n");
    sb.append("    noActiveTerminal: ").append(toIndentedString(noActiveTerminal)).append("\n");
    sb.append("    silentTerminals: ").append(toIndentedString(silentTerminals)).append("\n");
    sb.append("}");
    return sb.toString();
  }

  /**
   * Convert the given object to string with each line indented by 4 spaces
   * (except the first line).
   */
  private String toIndentedString(Object o) {
    if (o == null) {
      return "null";
    }
    return o.toString().replace("\n", "\n    ");
  }
}

