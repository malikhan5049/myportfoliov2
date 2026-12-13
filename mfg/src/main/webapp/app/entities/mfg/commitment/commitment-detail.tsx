import React, { useEffect } from 'react';
import { Button, Col, Row } from 'react-bootstrap';
import { TextFormat, Translate } from 'react-jhipster';
import { Link, useParams } from 'react-router';

import { FontAwesomeIcon } from '@fortawesome/react-fontawesome';

import { APP_DATE_FORMAT } from 'app/config/constants';
import { useAppDispatch, useAppSelector } from 'app/config/store';

import { getEntity } from './commitment.reducer';

export const CommitmentDetail = () => {
  const dispatch = useAppDispatch();

  const { id } = useParams<'id'>();

  useEffect(() => {
    dispatch(getEntity(id!));
  }, []);

  const commitmentEntity = useAppSelector(state => state.mfg.commitment.entity);
  return (
    <Row>
      <Col md="8">
        <h2 data-cy="commitmentDetailsHeading">
          <Translate contentKey="mfgApp.mfgCommitment.detail.title">Commitment</Translate>
        </h2>
        <dl className="jh-entity-details">
          <dt>
            <span id="id">
              <Translate contentKey="global.field.id">ID</Translate>
            </span>
          </dt>
          <dd>{commitmentEntity.id}</dd>
          <dt>
            <span id="userKey">
              <Translate contentKey="mfgApp.mfgCommitment.userKey">User Key</Translate>
            </span>
          </dt>
          <dd>{commitmentEntity.userKey}</dd>
          <dt>
            <span id="kind">
              <Translate contentKey="mfgApp.mfgCommitment.kind">Kind</Translate>
            </span>
          </dt>
          <dd>{commitmentEntity.kind}</dd>
          <dt>
            <span id="status">
              <Translate contentKey="mfgApp.mfgCommitment.status">Status</Translate>
            </span>
          </dt>
          <dd>{commitmentEntity.status}</dd>
          <dt>
            <span id="startsAt">
              <Translate contentKey="mfgApp.mfgCommitment.startsAt">Starts At</Translate>
            </span>
          </dt>
          <dd>
            {commitmentEntity.startsAt ? <TextFormat value={commitmentEntity.startsAt} type="date" format={APP_DATE_FORMAT} /> : null}
          </dd>
          <dt>
            <span id="deadline">
              <Translate contentKey="mfgApp.mfgCommitment.deadline">Deadline</Translate>
            </span>
          </dt>
          <dd>
            {commitmentEntity.deadline ? <TextFormat value={commitmentEntity.deadline} type="date" format={APP_DATE_FORMAT} /> : null}
          </dd>
          <dt>
            <span id="city">
              <Translate contentKey="mfgApp.mfgCommitment.city">City</Translate>
            </span>
          </dt>
          <dd>{commitmentEntity.city}</dd>
          <dt>
            <span id="budgetAmount">
              <Translate contentKey="mfgApp.mfgCommitment.budgetAmount">Budget Amount</Translate>
            </span>
          </dt>
          <dd>{commitmentEntity.budgetAmount}</dd>
        </dl>
        <Button as={Link as any} to="/mfg/commitment" replace variant="info" data-cy="entityDetailsBackButton">
          <FontAwesomeIcon icon="arrow-left" />{' '}
          <span className="d-none d-md-inline">
            <Translate contentKey="entity.action.back">Back</Translate>
          </span>
        </Button>
        &nbsp;
        <Button as={Link as any} to={`/mfg/commitment/${commitmentEntity.id}/edit`} replace variant="primary">
          <FontAwesomeIcon icon="pencil-alt" />{' '}
          <span className="d-none d-md-inline">
            <Translate contentKey="entity.action.edit">Edit</Translate>
          </span>
        </Button>
      </Col>
    </Row>
  );
};

export default CommitmentDetail;
