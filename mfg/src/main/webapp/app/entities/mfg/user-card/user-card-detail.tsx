import React, { useEffect } from 'react';
import { Button, Col, Row } from 'react-bootstrap';
import { Translate } from 'react-jhipster';
import { Link, useParams } from 'react-router';

import { FontAwesomeIcon } from '@fortawesome/react-fontawesome';

import { useAppDispatch, useAppSelector } from 'app/config/store';

import { getEntity } from './user-card.reducer';

export const UserCardDetail = () => {
  const dispatch = useAppDispatch();

  const { id } = useParams<'id'>();

  useEffect(() => {
    dispatch(getEntity(id!));
  }, []);

  const userCardEntity = useAppSelector(state => state.mfg.userCard.entity);
  return (
    <Row>
      <Col md="8">
        <h2 data-cy="userCardDetailsHeading">
          <Translate contentKey="mfgApp.mfgUserCard.detail.title">UserCard</Translate>
        </h2>
        <dl className="jh-entity-details">
          <dt>
            <span id="id">
              <Translate contentKey="global.field.id">ID</Translate>
            </span>
          </dt>
          <dd>{userCardEntity.id}</dd>
          <dt>
            <span id="userKey">
              <Translate contentKey="mfgApp.mfgUserCard.userKey">User Key</Translate>
            </span>
          </dt>
          <dd>{userCardEntity.userKey}</dd>
          <dt>
            <span id="label">
              <Translate contentKey="mfgApp.mfgUserCard.label">Label</Translate>
            </span>
          </dt>
          <dd>{userCardEntity.label}</dd>
          <dt>
            <Translate contentKey="mfgApp.mfgUserCard.cardProduct">Card Product</Translate>
          </dt>
          <dd>{userCardEntity.cardProduct ? userCardEntity.cardProduct.id : ''}</dd>
        </dl>
        <Button as={Link as any} to="/mfg/user-card" replace variant="info" data-cy="entityDetailsBackButton">
          <FontAwesomeIcon icon="arrow-left" />{' '}
          <span className="d-none d-md-inline">
            <Translate contentKey="entity.action.back">Back</Translate>
          </span>
        </Button>
        &nbsp;
        <Button as={Link as any} to={`/mfg/user-card/${userCardEntity.id}/edit`} replace variant="primary">
          <FontAwesomeIcon icon="pencil-alt" />{' '}
          <span className="d-none d-md-inline">
            <Translate contentKey="entity.action.edit">Edit</Translate>
          </span>
        </Button>
      </Col>
    </Row>
  );
};

export default UserCardDetail;
