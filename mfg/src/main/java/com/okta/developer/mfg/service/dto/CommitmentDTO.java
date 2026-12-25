package com.okta.developer.mfg.service.dto;

import com.okta.developer.mfg.domain.enumeration.CommitmentKind;
import jakarta.validation.constraints.*;
import java.io.Serializable;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;

/**
 * A DTO for the {@link com.okta.developer.mfg.domain.Commitment} entity.
 */
@SuppressWarnings("common-java:DuplicatedBlocks")
public class CommitmentDTO implements Serializable {

    private Long id;

    @NotNull
    private String userKey;

    @NotNull
    private CommitmentKind kind;

    private String status;

    private Instant startsAt;

    private Instant deadline;

    private String city;

    private BigDecimal budgetAmount;

    private String title;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getUserKey() {
        return userKey;
    }

    public void setUserKey(String userKey) {
        this.userKey = userKey;
    }

    public CommitmentKind getKind() {
        return kind;
    }

    public void setKind(CommitmentKind kind) {
        this.kind = kind;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Instant getStartsAt() {
        return startsAt;
    }

    public void setStartsAt(Instant startsAt) {
        this.startsAt = startsAt;
    }

    public Instant getDeadline() {
        return deadline;
    }

    public void setDeadline(Instant deadline) {
        this.deadline = deadline;
    }

    public String getCity() {
        return city;
    }

    public void setCity(String city) {
        this.city = city;
    }

    public BigDecimal getBudgetAmount() {
        return budgetAmount;
    }

    public void setBudgetAmount(BigDecimal budgetAmount) {
        this.budgetAmount = budgetAmount;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof CommitmentDTO)) {
            return false;
        }

        CommitmentDTO commitmentDTO = (CommitmentDTO) o;
        if (this.id == null) {
            return false;
        }
        return Objects.equals(this.id, commitmentDTO.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(this.id);
    }

    // prettier-ignore
    @Override
    public String toString() {
        return "CommitmentDTO{" +
            "id=" + getId() +
            ", userKey='" + getUserKey() + "'" +
            ", kind='" + getKind() + "'" +
            ", status='" + getStatus() + "'" +
            ", startsAt='" + getStartsAt() + "'" +
            ", deadline='" + getDeadline() + "'" +
            ", city='" + getCity() + "'" +
            ", budgetAmount=" + getBudgetAmount() +
            ", title='" + getTitle() + "'" +
            "}";
    }
}
