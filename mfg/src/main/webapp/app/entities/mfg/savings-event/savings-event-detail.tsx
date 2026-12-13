import React, { useEffect } from 'react';
import { Button, Col, Row } from 'react-bootstrap';
import { TextFormat, Translate } from 'react-jhipster';
import { Link, useParams } from 'react-router';

import { FontAwesomeIcon } from '@fortawesome/react-fontawesome';

import { APP_DATE_FORMAT } from 'app/config/constants';
import { useAppDispatch, useAppSelector } from 'app/config/store';

import { getEntity } from './savings-event.reducer';

export const SavingsEventDetail = () => {
  const dispatch = useAppDispatch();

  const { id } = useParams<'id'>();

  useEffect(() => {
    dispatch(getEntity(id!));
  }, []);

  const savingsEventEntity = useAppSelector(state => state.mfg.savingsEvent.entity);
  return (
    <Row>
      <Col md="8">
        <h2 data-cy="savingsEventDetailsHeading">
          <Translate contentKey="mfgApp.mfgSavingsEvent.detail.title">SavingsEvent</Translate>
        </h2>
        <dl className="jh-entity-details">
          <dt>
            <span id="id">
              <Translate contentKey="global.field.id">ID</Translate>
            </span>
          </dt>
          <dd>{savingsEventEntity.id}</dd>
          <dt>
            <span id="userKey">
              <Translate contentKey="mfgApp.mfgSavingsEvent.userKey">User Key</Translate>
            </span>
          </dt>
          <dd>{savingsEventEntity.userKey}</dd>
          <dt>
            <span id="amount">
              <Translate contentKey="mfgApp.mfgSavingsEvent.amount">Amount</Translate>
            </span>
          </dt>
          <dd>{savingsEventEntity.amount}</dd>
          <dt>
            <span id="grade">
              <Translate contentKey="mfgApp.mfgSavingsEvent.grade">Grade</Translate>
            </span>
          </dt>
          <dd>{savingsEventEntity.grade}</dd>
          <dt>
            <span id="evidenceRef">
              <Translate contentKey="mfgApp.mfgSavingsEvent.evidenceRef">Evidence Ref</Translate>
            </span>
          </dt>
          <dd>{savingsEventEntity.evidenceRef}</dd>
          <dt>
            <span id="occurredAt">
              <Translate contentKey="mfgApp.mfgSavingsEvent.occurredAt">Occurred At</Translate>
            </span>
          </dt>
          <dd>
            {savingsEventEntity.occurredAt ? (
              <TextFormat value={savingsEventEntity.occurredAt} type="date" format={APP_DATE_FORMAT} />
            ) : null}
          </dd>
          <dt>
            <Translate contentKey="mfgApp.mfgSavingsEvent.commitmentItem">Commitment Item</Translate>
          </dt>
          <dd>{savingsEventEntity.commitmentItem ? savingsEventEntity.commitmentItem.id : ''}</dd>
          <dt>
            <Translate contentKey="mfgApp.mfgSavingsEvent.offer">Offer</Translate>
          </dt>
          <dd>{savingsEventEntity.offer ? savingsEventEntity.offer.id : ''}</dd>
        </dl>
        <Button as={Link as any} to="/mfg/savings-event" replace variant="info" data-cy="entityDetailsBackButton">
          <FontAwesomeIcon icon="arrow-left" />{' '}
          <span className="d-none d-md-inline">
            <Translate contentKey="entity.action.back">Back</Translate>
          </span>
        </Button>
        &nbsp;
        <Button as={Link as any} to={`/mfg/savings-event/${savingsEventEntity.id}/edit`} replace variant="primary">
          <FontAwesomeIcon icon="pencil-alt" />{' '}
          <span className="d-none d-md-inline">
            <Translate contentKey="entity.action.edit">Edit</Translate>
          </span>
        </Button>
      </Col>
    </Row>
  );
};

export default SavingsEventDetail;
