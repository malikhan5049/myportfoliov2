import React, { useEffect } from 'react';
import { Button, Col, Row } from 'react-bootstrap';
import { TextFormat, Translate } from 'react-jhipster';
import { Link, useParams } from 'react-router';

import { FontAwesomeIcon } from '@fortawesome/react-fontawesome';

import { APP_DATE_FORMAT } from 'app/config/constants';
import { useAppDispatch, useAppSelector } from 'app/config/store';

import { getEntity } from './usage-event.reducer';

export const UsageEventDetail = () => {
  const dispatch = useAppDispatch();

  const { id } = useParams<'id'>();

  useEffect(() => {
    dispatch(getEntity(id!));
  }, []);

  const usageEventEntity = useAppSelector(state => state.mfg.usageEvent.entity);
  return (
    <Row>
      <Col md="8">
        <h2 data-cy="usageEventDetailsHeading">
          <Translate contentKey="mfgApp.mfgUsageEvent.detail.title">UsageEvent</Translate>
        </h2>
        <dl className="jh-entity-details">
          <dt>
            <span id="id">
              <Translate contentKey="global.field.id">ID</Translate>
            </span>
          </dt>
          <dd>{usageEventEntity.id}</dd>
          <dt>
            <span id="feature">
              <Translate contentKey="mfgApp.mfgUsageEvent.feature">Feature</Translate>
            </span>
          </dt>
          <dd>{usageEventEntity.feature}</dd>
          <dt>
            <span id="costUnits">
              <Translate contentKey="mfgApp.mfgUsageEvent.costUnits">Cost Units</Translate>
            </span>
          </dt>
          <dd>{usageEventEntity.costUnits}</dd>
          <dt>
            <span id="occurredAt">
              <Translate contentKey="mfgApp.mfgUsageEvent.occurredAt">Occurred At</Translate>
            </span>
          </dt>
          <dd>
            {usageEventEntity.occurredAt ? <TextFormat value={usageEventEntity.occurredAt} type="date" format={APP_DATE_FORMAT} /> : null}
          </dd>
        </dl>
        <Button as={Link as any} to="/mfg/usage-event" replace variant="info" data-cy="entityDetailsBackButton">
          <FontAwesomeIcon icon="arrow-left" />{' '}
          <span className="d-none d-md-inline">
            <Translate contentKey="entity.action.back">Back</Translate>
          </span>
        </Button>
        &nbsp;
        <Button as={Link as any} to={`/mfg/usage-event/${usageEventEntity.id}/edit`} replace variant="primary">
          <FontAwesomeIcon icon="pencil-alt" />{' '}
          <span className="d-none d-md-inline">
            <Translate contentKey="entity.action.edit">Edit</Translate>
          </span>
        </Button>
      </Col>
    </Row>
  );
};

export default UsageEventDetail;
