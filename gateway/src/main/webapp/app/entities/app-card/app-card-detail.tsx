import React, { useEffect } from 'react';
import { Button, Col, Row } from 'react-bootstrap';
import { TextFormat, Translate } from 'react-jhipster';
import { Link, useParams } from 'react-router';

import { FontAwesomeIcon } from '@fortawesome/react-fontawesome';

import { APP_DATE_FORMAT } from 'app/config/constants';
import { useAppDispatch, useAppSelector } from 'app/config/store';

import { getEntity } from './app-card.reducer';

export const AppCardDetail = () => {
  const dispatch = useAppDispatch();

  const { id } = useParams<'id'>();

  useEffect(() => {
    dispatch(getEntity(id!));
  }, []);

  const appCardEntity = useAppSelector(state => state.gateway.appCard.entity);
  return (
    <Row>
      <Col md="8">
        <h2 data-cy="appCardDetailsHeading">
          <Translate contentKey="gatewayApp.appCard.detail.title">AppCard</Translate>
        </h2>
        <dl className="jh-entity-details">
          <dt>
            <span id="id">
              <Translate contentKey="global.field.id">ID</Translate>
            </span>
          </dt>
          <dd>{appCardEntity.id}</dd>
          <dt>
            <span id="title">
              <Translate contentKey="gatewayApp.appCard.title">Title</Translate>
            </span>
          </dt>
          <dd>{appCardEntity.title}</dd>
          <dt>
            <span id="description">
              <Translate contentKey="gatewayApp.appCard.description">Description</Translate>
            </span>
          </dt>
          <dd>{appCardEntity.description}</dd>
          <dt>
            <span id="classification">
              <Translate contentKey="gatewayApp.appCard.classification">Classification</Translate>
            </span>
          </dt>
          <dd>{appCardEntity.classification}</dd>
          <dt>
            <span id="tags">
              <Translate contentKey="gatewayApp.appCard.tags">Tags</Translate>
            </span>
          </dt>
          <dd>{appCardEntity.tags}</dd>
          <dt>
            <span id="internal">
              <Translate contentKey="gatewayApp.appCard.internal">Internal</Translate>
            </span>
          </dt>
          <dd>{appCardEntity.internal ? 'true' : 'false'}</dd>
          <dt>
            <span id="serviceKey">
              <Translate contentKey="gatewayApp.appCard.serviceKey">Service Key</Translate>
            </span>
          </dt>
          <dd>{appCardEntity.serviceKey}</dd>
          <dt>
            <span id="developerName">
              <Translate contentKey="gatewayApp.appCard.developerName">Developer Name</Translate>
            </span>
          </dt>
          <dd>{appCardEntity.developerName}</dd>
          <dt>
            <span id="developerAvatarUrl">
              <Translate contentKey="gatewayApp.appCard.developerAvatarUrl">Developer Avatar Url</Translate>
            </span>
          </dt>
          <dd>{appCardEntity.developerAvatarUrl}</dd>
          <dt>
            <span id="coverImageUrl">
              <Translate contentKey="gatewayApp.appCard.coverImageUrl">Cover Image Url</Translate>
            </span>
          </dt>
          <dd>{appCardEntity.coverImageUrl}</dd>
          <dt>
            <span id="targetUrl">
              <Translate contentKey="gatewayApp.appCard.targetUrl">Target Url</Translate>
            </span>
          </dt>
          <dd>{appCardEntity.targetUrl}</dd>
          <dt>
            <span id="repoUrl">
              <Translate contentKey="gatewayApp.appCard.repoUrl">Repo Url</Translate>
            </span>
          </dt>
          <dd>{appCardEntity.repoUrl}</dd>
          <dt>
            <span id="appStoreUrl">
              <Translate contentKey="gatewayApp.appCard.appStoreUrl">App Store Url</Translate>
            </span>
          </dt>
          <dd>{appCardEntity.appStoreUrl}</dd>
          <dt>
            <span id="menuLinks">
              <Translate contentKey="gatewayApp.appCard.menuLinks">Menu Links</Translate>
            </span>
          </dt>
          <dd>{appCardEntity.menuLinks}</dd>
          <dt>
            <span id="addedDate">
              <Translate contentKey="gatewayApp.appCard.addedDate">Added Date</Translate>
            </span>
          </dt>
          <dd>{appCardEntity.addedDate ? <TextFormat value={appCardEntity.addedDate} type="date" format={APP_DATE_FORMAT} /> : null}</dd>
          <dt>
            <span id="setupMinutes">
              <Translate contentKey="gatewayApp.appCard.setupMinutes">Setup Minutes</Translate>
            </span>
          </dt>
          <dd>{appCardEntity.setupMinutes}</dd>
          <dt>
            <span id="upvotes">
              <Translate contentKey="gatewayApp.appCard.upvotes">Upvotes</Translate>
            </span>
          </dt>
          <dd>{appCardEntity.upvotes}</dd>
          <dt>
            <span id="downvotes">
              <Translate contentKey="gatewayApp.appCard.downvotes">Downvotes</Translate>
            </span>
          </dt>
          <dd>{appCardEntity.downvotes}</dd>
          <dt>
            <span id="commentCount">
              <Translate contentKey="gatewayApp.appCard.commentCount">Comment Count</Translate>
            </span>
          </dt>
          <dd>{appCardEntity.commentCount}</dd>
          <dt>
            <span id="impressions">
              <Translate contentKey="gatewayApp.appCard.impressions">Impressions</Translate>
            </span>
          </dt>
          <dd>{appCardEntity.impressions}</dd>
        </dl>
        <Button as={Link as any} to="/app-card" replace variant="info" data-cy="entityDetailsBackButton">
          <FontAwesomeIcon icon="arrow-left" />{' '}
          <span className="d-none d-md-inline">
            <Translate contentKey="entity.action.back">Back</Translate>
          </span>
        </Button>
        &nbsp;
        <Button as={Link as any} to={`/app-card/${appCardEntity.id}/edit`} replace variant="primary">
          <FontAwesomeIcon icon="pencil-alt" />{' '}
          <span className="d-none d-md-inline">
            <Translate contentKey="entity.action.edit">Edit</Translate>
          </span>
        </Button>
      </Col>
    </Row>
  );
};

export default AppCardDetail;
