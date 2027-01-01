package com.sunsetbeach.model;

import java.net.URI;
import java.util.Objects;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.sunsetbeach.model.RoomConflict;
import com.sunsetbeach.model.TodayBoardEntry;
import com.sunsetbeach.model.WebBookingRequest;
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
 * Response of &#x60;GET /bookings/today&#x60; - the front desk&#39;s daily working set, in the three groups reception actually thinks in. &#x60;arrivingToday&#x60; (&#x60;checkIn&#x60; &#x3D; today, &#x60;occupancyStatus&#x60; &#x3D; &#x60;EXPECTED&#x60;; until 06:00 hotel time also yesterday&#39;s arrivals who have not come yet, first in the list, see &#x60;TodayBoardEntry.dueYesterday&#x60;), &#x60;departingToday&#x60; (&#x60;checkOut&#x60; on or before today, &#x60;occupancyStatus&#x60; &#x3D; &#x60;CHECKED_IN&#x60; - an overdue guest who should have left on an earlier day is still due out, see &#x60;TodayBoardEntry.overdueDays&#x60;), or &#x60;inHouse&#x60; (&#x60;occupancyStatus&#x60; &#x3D; &#x60;CHECKED_IN&#x60;, regardless of date - a guest mid-stay, not just one departing today; &#x60;departingToday&#x60; is a subset by date, not a separate population). A booking marked &#x60;NO_SHOW&#x60; or already &#x60;CHECKED_OUT&#x60; today appears in none of the three - it&#39;s no longer part of today&#39;s open work. 
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", comments = "Generator version: 7.10.0")
public class TodayBoard {

  @Valid
  private List<@Valid WebBookingRequest> webRequests = new ArrayList<>();

  @Valid
  private List<@Valid RoomConflict> roomConflicts = new ArrayList<>();

  @Valid
  private List<@Valid TodayBoardEntry> arrivingToday = new ArrayList<>();

  @Valid
  private List<@Valid TodayBoardEntry> departingToday = new ArrayList<>();

  @Valid
  private List<@Valid TodayBoardEntry> inHouse = new ArrayList<>();

  public TodayBoard() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public TodayBoard(List<@Valid TodayBoardEntry> arrivingToday, List<@Valid TodayBoardEntry> departingToday, List<@Valid TodayBoardEntry> inHouse) {
    this.arrivingToday = arrivingToday;
    this.departingToday = departingToday;
    this.inHouse = inHouse;
  }

  public TodayBoard webRequests(List<@Valid WebBookingRequest> webRequests) {
    this.webRequests = webRequests;
    return this;
  }

  public TodayBoard addWebRequestsItem(WebBookingRequest webRequestsItem) {
    if (this.webRequests == null) {
      this.webRequests = new ArrayList<>();
    }
    this.webRequests.add(webRequestsItem);
    return this;
  }

  /**
   * Booking requests made on the website that nobody has answered (source `PUBLIC`, still `NEW`), oldest first. Each is cancelled by the system at `cancelsAt` unless its status is changed. 
   * @return webRequests
   */
  @Valid 
  @JsonProperty("webRequests")
  public List<@Valid WebBookingRequest> getWebRequests() {
    return webRequests;
  }

  public void setWebRequests(List<@Valid WebBookingRequest> webRequests) {
    this.webRequests = webRequests;
  }

  public TodayBoard roomConflicts(List<@Valid RoomConflict> roomConflicts) {
    this.roomConflicts = roomConflicts;
    return this;
  }

  public TodayBoard addRoomConflictsItem(RoomConflict roomConflictsItem) {
    if (this.roomConflicts == null) {
      this.roomConflicts = new ArrayList<>();
    }
    this.roomConflicts.add(roomConflictsItem);
    return this;
  }

  /**
   * Today's room conflicts, worked out from the same facts the entries carry (who is physically in which room, today's arrivals and moves, arrivals without a room). The ones to act on first, then the informational ones; empty when there are none. 
   * @return roomConflicts
   */
  @Valid 
  @JsonProperty("roomConflicts")
  public List<@Valid RoomConflict> getRoomConflicts() {
    return roomConflicts;
  }

  public void setRoomConflicts(List<@Valid RoomConflict> roomConflicts) {
    this.roomConflicts = roomConflicts;
  }

  public TodayBoard arrivingToday(List<@Valid TodayBoardEntry> arrivingToday) {
    this.arrivingToday = arrivingToday;
    return this;
  }

  public TodayBoard addArrivingTodayItem(TodayBoardEntry arrivingTodayItem) {
    if (this.arrivingToday == null) {
      this.arrivingToday = new ArrayList<>();
    }
    this.arrivingToday.add(arrivingTodayItem);
    return this;
  }

  /**
   * Get arrivingToday
   * @return arrivingToday
   */
  @NotNull @Valid 
  @JsonProperty("arrivingToday")
  public List<@Valid TodayBoardEntry> getArrivingToday() {
    return arrivingToday;
  }

  public void setArrivingToday(List<@Valid TodayBoardEntry> arrivingToday) {
    this.arrivingToday = arrivingToday;
  }

  public TodayBoard departingToday(List<@Valid TodayBoardEntry> departingToday) {
    this.departingToday = departingToday;
    return this;
  }

  public TodayBoard addDepartingTodayItem(TodayBoardEntry departingTodayItem) {
    if (this.departingToday == null) {
      this.departingToday = new ArrayList<>();
    }
    this.departingToday.add(departingTodayItem);
    return this;
  }

  /**
   * Get departingToday
   * @return departingToday
   */
  @NotNull @Valid 
  @JsonProperty("departingToday")
  public List<@Valid TodayBoardEntry> getDepartingToday() {
    return departingToday;
  }

  public void setDepartingToday(List<@Valid TodayBoardEntry> departingToday) {
    this.departingToday = departingToday;
  }

  public TodayBoard inHouse(List<@Valid TodayBoardEntry> inHouse) {
    this.inHouse = inHouse;
    return this;
  }

  public TodayBoard addInHouseItem(TodayBoardEntry inHouseItem) {
    if (this.inHouse == null) {
      this.inHouse = new ArrayList<>();
    }
    this.inHouse.add(inHouseItem);
    return this;
  }

  /**
   * Get inHouse
   * @return inHouse
   */
  @NotNull @Valid 
  @JsonProperty("inHouse")
  public List<@Valid TodayBoardEntry> getInHouse() {
    return inHouse;
  }

  public void setInHouse(List<@Valid TodayBoardEntry> inHouse) {
    this.inHouse = inHouse;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    TodayBoard todayBoard = (TodayBoard) o;
    return Objects.equals(this.webRequests, todayBoard.webRequests) &&
        Objects.equals(this.roomConflicts, todayBoard.roomConflicts) &&
        Objects.equals(this.arrivingToday, todayBoard.arrivingToday) &&
        Objects.equals(this.departingToday, todayBoard.departingToday) &&
        Objects.equals(this.inHouse, todayBoard.inHouse);
  }

  @Override
  public int hashCode() {
    return Objects.hash(webRequests, roomConflicts, arrivingToday, departingToday, inHouse);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class TodayBoard {\n");
    sb.append("    webRequests: ").append(toIndentedString(webRequests)).append("\n");
    sb.append("    roomConflicts: ").append(toIndentedString(roomConflicts)).append("\n");
    sb.append("    arrivingToday: ").append(toIndentedString(arrivingToday)).append("\n");
    sb.append("    departingToday: ").append(toIndentedString(departingToday)).append("\n");
    sb.append("    inHouse: ").append(toIndentedString(inHouse)).append("\n");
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

