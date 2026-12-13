import React, { useEffect } from 'react';
import { Button, Col, Row } from 'react-bootstrap';
import { TextFormat, Translate } from 'react-jhipster';
import { Link, useParams } from 'react-router';

import { FontAwesomeIcon } from '@fortawesome/react-fontawesome';

import { APP_DATE_FORMAT } from 'app/config/constants';
import { useAppDispatch, useAppSelector } from 'app/config/store';

import { getEntity } from './budget-envelope.reducer';

export const BudgetEnvelopeDetail = () => {
  const dispatch = useAppDispatch();

  const { id } = useParams<'id'>();

  useEffect(() => {
    dispatch(getEntity(id!));
  }, []);

  const budgetEnvelopeEntity = useAppSelector(state => state.mfg.budgetEnvelope.entity);
  return (
    <Row>
      <Col md="8">
        <h2 data-cy="budgetEnvelopeDetailsHeading">
          <Translate contentKey="mfgApp.mfgBudgetEnvelope.detail.title">BudgetEnvelope</Translate>
        </h2>
        <dl className="jh-entity-details">
          <dt>
            <span id="id">
              <Translate contentKey="global.field.id">ID</Translate>
            </span>
          </dt>
          <dd>{budgetEnvelopeEntity.id}</dd>
          <dt>
            <span id="userKey">
              <Translate contentKey="mfgApp.mfgBudgetEnvelope.userKey">User Key</Translate>
            </span>
          </dt>
          <dd>{budgetEnvelopeEntity.userKey}</dd>
          <dt>
            <span id="category">
              <Translate contentKey="mfgApp.mfgBudgetEnvelope.category">Category</Translate>
            </span>
          </dt>
          <dd>{budgetEnvelopeEntity.category}</dd>
          <dt>
            <span id="periodStart">
              <Translate contentKey="mfgApp.mfgBudgetEnvelope.periodStart">Period Start</Translate>
            </span>
          </dt>
          <dd>
            {budgetEnvelopeEntity.periodStart ? (
              <TextFormat value={budgetEnvelopeEntity.periodStart} type="date" format={APP_DATE_FORMAT} />
            ) : null}
          </dd>
          <dt>
            <span id="periodEnd">
              <Translate contentKey="mfgApp.mfgBudgetEnvelope.periodEnd">Period End</Translate>
            </span>
          </dt>
          <dd>
            {budgetEnvelopeEntity.periodEnd ? (
              <TextFormat value={budgetEnvelopeEntity.periodEnd} type="date" format={APP_DATE_FORMAT} />
            ) : null}
          </dd>
          <dt>
            <span id="amount">
              <Translate contentKey="mfgApp.mfgBudgetEnvelope.amount">Amount</Translate>
            </span>
          </dt>
          <dd>{budgetEnvelopeEntity.amount}</dd>
        </dl>
        <Button as={Link as any} to="/mfg/budget-envelope" replace variant="info" data-cy="entityDetailsBackButton">
          <FontAwesomeIcon icon="arrow-left" />{' '}
          <span className="d-none d-md-inline">
            <Translate contentKey="entity.action.back">Back</Translate>
          </span>
        </Button>
        &nbsp;
        <Button as={Link as any} to={`/mfg/budget-envelope/${budgetEnvelopeEntity.id}/edit`} replace variant="primary">
          <FontAwesomeIcon icon="pencil-alt" />{' '}
          <span className="d-none d-md-inline">
            <Translate contentKey="entity.action.edit">Edit</Translate>
          </span>
        </Button>
      </Col>
    </Row>
  );
};

export default BudgetEnvelopeDetail;
