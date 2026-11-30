package com.okta.developer.gateway.domain;

import jakarta.validation.constraints.*;
import java.io.Serial;
import java.io.Serializable;
import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

/**
 * A AppCard.
 */
@Table("app_card")
@SuppressWarnings("common-java:DuplicatedBlocks")
public class AppCard implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Id
    @Column("id")
    private Long id;

    @NotNull
    @Column("title")
    private String title;

    @NotNull
    @Size(max = 280)
    @Column("description")
    private String description;

    @NotNull
    @Column("classification")
    private String classification;

    @Column("tags")
    private String tags;

    @NotNull
    @Column("internal")
    private Boolean internal;

    @Column("service_key")
    private String serviceKey;

    @Column("developer_name")
    private String developerName;

    @Column("developer_avatar_url")
    private String developerAvatarUrl;

    @Size(max = 2_000_000)
    @Column("cover_image_url")
    private String coverImageUrl;

    @NotNull
    @Column("target_url")
    private String targetUrl;

    @Column("repo_url")
    private String repoUrl;

    @Column("app_store_url")
    private String appStoreUrl;

    @Column("menu_links")
    private String menuLinks;

    @NotNull
    @Column("added_date")
    private Instant addedDate;

    @Column("setup_minutes")
    private Integer setupMinutes;

    @NotNull
    @Column("upvotes")
    private Integer upvotes;

    @NotNull
    @Column("downvotes")
    private Integer downvotes;

    @NotNull
    @Column("comment_count")
    private Integer commentCount;

    @NotNull
    @Column("impressions")
    private Integer impressions;

    // jhipster-needle-entity-add-field - JHipster will add fields here

    public Long getId() {
        return this.id;
    }

    public AppCard id(Long id) {
        this.setId(id);
        return this;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getTitle() {
        return this.title;
    }

    public AppCard title(String title) {
        this.setTitle(title);
        return this;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getDescription() {
        return this.description;
    }

    public AppCard description(String description) {
        this.setDescription(description);
        return this;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getClassification() {
        return this.classification;
    }

    public AppCard classification(String classification) {
        this.setClassification(classification);
        return this;
    }

    public void setClassification(String classification) {
        this.classification = classification;
    }

    public String getTags() {
        return this.tags;
    }

    public AppCard tags(String tags) {
        this.setTags(tags);
        return this;
    }

    public void setTags(String tags) {
        this.tags = tags;
    }

    public Boolean getInternal() {
        return this.internal;
    }

    public AppCard internal(Boolean internal) {
        this.setInternal(internal);
        return this;
    }

    public void setInternal(Boolean internal) {
        this.internal = internal;
    }

    public String getServiceKey() {
        return this.serviceKey;
    }

    public AppCard serviceKey(String serviceKey) {
        this.setServiceKey(serviceKey);
        return this;
    }

    public void setServiceKey(String serviceKey) {
        this.serviceKey = serviceKey;
    }

    public String getDeveloperName() {
        return this.developerName;
    }

    public AppCard developerName(String developerName) {
        this.setDeveloperName(developerName);
        return this;
    }

    public void setDeveloperName(String developerName) {
        this.developerName = developerName;
    }

    public String getDeveloperAvatarUrl() {
        return this.developerAvatarUrl;
    }

    public AppCard developerAvatarUrl(String developerAvatarUrl) {
        this.setDeveloperAvatarUrl(developerAvatarUrl);
        return this;
    }

    public void setDeveloperAvatarUrl(String developerAvatarUrl) {
        this.developerAvatarUrl = developerAvatarUrl;
    }

    public String getCoverImageUrl() {
        return this.coverImageUrl;
    }

    public AppCard coverImageUrl(String coverImageUrl) {
        this.setCoverImageUrl(coverImageUrl);
        return this;
    }

    public void setCoverImageUrl(String coverImageUrl) {
        this.coverImageUrl = coverImageUrl;
    }

    public String getTargetUrl() {
        return this.targetUrl;
    }

    public AppCard targetUrl(String targetUrl) {
        this.setTargetUrl(targetUrl);
        return this;
    }

    public void setTargetUrl(String targetUrl) {
        this.targetUrl = targetUrl;
    }

    public String getRepoUrl() {
        return this.repoUrl;
    }

    public AppCard repoUrl(String repoUrl) {
        this.setRepoUrl(repoUrl);
        return this;
    }

    public void setRepoUrl(String repoUrl) {
        this.repoUrl = repoUrl;
    }

    public String getAppStoreUrl() {
        return this.appStoreUrl;
    }

    public AppCard appStoreUrl(String appStoreUrl) {
        this.setAppStoreUrl(appStoreUrl);
        return this;
    }

    public void setAppStoreUrl(String appStoreUrl) {
        this.appStoreUrl = appStoreUrl;
    }

    public String getMenuLinks() {
        return this.menuLinks;
    }

    public AppCard menuLinks(String menuLinks) {
        this.setMenuLinks(menuLinks);
        return this;
    }

    public void setMenuLinks(String menuLinks) {
        this.menuLinks = menuLinks;
    }

    public Instant getAddedDate() {
        return this.addedDate;
    }

    public AppCard addedDate(Instant addedDate) {
        this.setAddedDate(addedDate);
        return this;
    }

    public void setAddedDate(Instant addedDate) {
        this.addedDate = addedDate;
    }

    public Integer getSetupMinutes() {
        return this.setupMinutes;
    }

    public AppCard setupMinutes(Integer setupMinutes) {
        this.setSetupMinutes(setupMinutes);
        return this;
    }

    public void setSetupMinutes(Integer setupMinutes) {
        this.setupMinutes = setupMinutes;
    }

    public Integer getUpvotes() {
        return this.upvotes;
    }

    public AppCard upvotes(Integer upvotes) {
        this.setUpvotes(upvotes);
        return this;
    }

    public void setUpvotes(Integer upvotes) {
        this.upvotes = upvotes;
    }

    public Integer getDownvotes() {
        return this.downvotes;
    }

    public AppCard downvotes(Integer downvotes) {
        this.setDownvotes(downvotes);
        return this;
    }

    public void setDownvotes(Integer downvotes) {
        this.downvotes = downvotes;
    }

    public Integer getCommentCount() {
        return this.commentCount;
    }

    public AppCard commentCount(Integer commentCount) {
        this.setCommentCount(commentCount);
        return this;
    }

    public void setCommentCount(Integer commentCount) {
        this.commentCount = commentCount;
    }

    public Integer getImpressions() {
        return this.impressions;
    }

    public AppCard impressions(Integer impressions) {
        this.setImpressions(impressions);
        return this;
    }

    public void setImpressions(Integer impressions) {
        this.impressions = impressions;
    }

    // jhipster-needle-entity-add-getters-setters - JHipster will add getters and setters here

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof AppCard)) {
            return false;
        }
        return getId() != null && getId().equals(((AppCard) o).getId());
    }

    @Override
    public int hashCode() {
        // see https://vladmihalcea.com/how-to-implement-equals-and-hashcode-using-the-jpa-entity-identifier/
        return getClass().hashCode();
    }

    // prettier-ignore
    @Override
    public String toString() {
        return "AppCard{" +
            "id=" + getId() +
            ", title='" + getTitle() + "'" +
            ", description='" + getDescription() + "'" +
            ", classification='" + getClassification() + "'" +
            ", tags='" + getTags() + "'" +
            ", internal='" + getInternal() + "'" +
            ", serviceKey='" + getServiceKey() + "'" +
            ", developerName='" + getDeveloperName() + "'" +
            ", developerAvatarUrl='" + getDeveloperAvatarUrl() + "'" +
            ", coverImageUrl='" + getCoverImageUrl() + "'" +
            ", targetUrl='" + getTargetUrl() + "'" +
            ", repoUrl='" + getRepoUrl() + "'" +
            ", appStoreUrl='" + getAppStoreUrl() + "'" +
            ", menuLinks='" + getMenuLinks() + "'" +
            ", addedDate='" + getAddedDate() + "'" +
            ", setupMinutes=" + getSetupMinutes() +
            ", upvotes=" + getUpvotes() +
            ", downvotes=" + getDownvotes() +
            ", commentCount=" + getCommentCount() +
            ", impressions=" + getImpressions() +
            "}";
    }
}
