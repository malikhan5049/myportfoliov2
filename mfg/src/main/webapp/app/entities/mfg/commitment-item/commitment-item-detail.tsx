import React, { useEffect } from 'react';
import { Button, Col, Row } from 'react-bootstrap';
import { TextFormat, Translate } from 'react-jhipster';
import { Link, useParams } from 'react-router';

import { FontAwesomeIcon } from '@fortawesome/react-fontawesome';

import { APP_DATE_FORMAT } from 'app/config/constants';
import { useAppDispatch, useAppSelector } from 'app/config/store';

import { getEntity } from './commitment-item.reducer';

export const CommitmentItemDetail = () => {
  const dispatch = useAppDispatch();

  const { id } = useParams<'id'>();

  useEffect(() => {
    dispatch(getEntity(id!));
  }, []);

  const commitmentItemEntity = useAppSelector(state => state.mfg.commitmentItem.entity);
  return (
    <Row>
      <Col md="8">
        <h2 data-cy="commitmentItemDetailsHeading">
          <Translate contentKey="mfgApp.mfgCommitmentItem.detail.title">CommitmentItem</Translate>
        </h2>
        <dl className="jh-entity-details">
          <dt>
            <span id="id">
              <Translate contentKey="global.field.id">ID</Translate>
            </span>
          </dt>
          <dd>{commitmentItemEntity.id}</dd>
          <dt>
            <span id="plannedAmount">
              <Translate contentKey="mfgApp.mfgCommitmentItem.plannedAmount">Planned Amount</Translate>
            </span>
          </dt>
          <dd>{commitmentItemEntity.plannedAmount}</dd>
          <dt>
            <span id="outcome">
              <Translate contentKey="mfgApp.mfgCommitmentItem.outcome">Outcome</Translate>
            </span>
          </dt>
          <dd>{commitmentItemEntity.outcome}</dd>
          <dt>
            <span id="resolvedAt">
              <Translate contentKey="mfgApp.mfgCommitmentItem.resolvedAt">Resolved At</Translate>
            </span>
          </dt>
          <dd>
            {commitmentItemEntity.resolvedAt ? (
              <TextFormat value={commitmentItemEntity.resolvedAt} type="date" format={APP_DATE_FORMAT} />
            ) : null}
          </dd>
          <dt>
            <Translate contentKey="mfgApp.mfgCommitmentItem.commitment">Commitment</Translate>
          </dt>
          <dd>{commitmentItemEntity.commitment ? commitmentItemEntity.commitment.id : ''}</dd>
          <dt>
            <Translate contentKey="mfgApp.mfgCommitmentItem.offer">Offer</Translate>
          </dt>
          <dd>{commitmentItemEntity.offer ? commitmentItemEntity.offer.id : ''}</dd>
        </dl>
        <Button as={Link as any} to="/mfg/commitment-item" replace variant="info" data-cy="entityDetailsBackButton">
          <FontAwesomeIcon icon="arrow-left" />{' '}
          <span className="d-none d-md-inline">
            <Translate contentKey="entity.action.back">Back</Translate>
          </span>
        </Button>
        &nbsp;
        <Button as={Link as any} to={`/mfg/commitment-item/${commitmentItemEntity.id}/edit`} replace variant="primary">
          <FontAwesomeIcon icon="pencil-alt" />{' '}
          <span className="d-none d-md-inline">
            <Translate contentKey="entity.action.edit">Edit</Translate>
          </span>
        </Button>
      </Col>
    </Row>
  );
};

export default CommitmentItemDetail;
