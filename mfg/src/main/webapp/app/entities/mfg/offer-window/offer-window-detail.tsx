import React, { useEffect } from 'react';
import { Button, Col, Row } from 'react-bootstrap';
import { TextFormat, Translate } from 'react-jhipster';
import { Link, useParams } from 'react-router';

import { FontAwesomeIcon } from '@fortawesome/react-fontawesome';

import { APP_DATE_FORMAT } from 'app/config/constants';
import { useAppDispatch, useAppSelector } from 'app/config/store';

import { getEntity } from './offer-window.reducer';

export const OfferWindowDetail = () => {
  const dispatch = useAppDispatch();

  const { id } = useParams<'id'>();

  useEffect(() => {
    dispatch(getEntity(id!));
  }, []);

  const offerWindowEntity = useAppSelector(state => state.mfg.offerWindow.entity);
  return (
    <Row>
      <Col md="8">
        <h2 data-cy="offerWindowDetailsHeading">
          <Translate contentKey="mfgApp.mfgOfferWindow.detail.title">OfferWindow</Translate>
        </h2>
        <dl className="jh-entity-details">
          <dt>
            <span id="id">
              <Translate contentKey="global.field.id">ID</Translate>
            </span>
          </dt>
          <dd>{offerWindowEntity.id}</dd>
          <dt>
            <span id="validFrom">
              <Translate contentKey="mfgApp.mfgOfferWindow.validFrom">Valid From</Translate>
            </span>
          </dt>
          <dd>
            {offerWindowEntity.validFrom ? <TextFormat value={offerWindowEntity.validFrom} type="date" format={APP_DATE_FORMAT} /> : null}
          </dd>
          <dt>
            <span id="validTo">
              <Translate contentKey="mfgApp.mfgOfferWindow.validTo">Valid To</Translate>
            </span>
          </dt>
          <dd>
            {offerWindowEntity.validTo ? <TextFormat value={offerWindowEntity.validTo} type="date" format={APP_DATE_FORMAT} /> : null}
          </dd>
          <dt>
            <span id="daysOfWeek">
              <Translate contentKey="mfgApp.mfgOfferWindow.daysOfWeek">Days Of Week</Translate>
            </span>
          </dt>
          <dd>{offerWindowEntity.daysOfWeek}</dd>
          <dt>
            <span id="startTime">
              <Translate contentKey="mfgApp.mfgOfferWindow.startTime">Start Time</Translate>
            </span>
          </dt>
          <dd>{offerWindowEntity.startTime}</dd>
          <dt>
            <span id="endTime">
              <Translate contentKey="mfgApp.mfgOfferWindow.endTime">End Time</Translate>
            </span>
          </dt>
          <dd>{offerWindowEntity.endTime}</dd>
          <dt>
            <span id="timezone">
              <Translate contentKey="mfgApp.mfgOfferWindow.timezone">Timezone</Translate>
            </span>
          </dt>
          <dd>{offerWindowEntity.timezone}</dd>
          <dt>
            <Translate contentKey="mfgApp.mfgOfferWindow.offer">Offer</Translate>
          </dt>
          <dd>{offerWindowEntity.offer ? offerWindowEntity.offer.id : ''}</dd>
        </dl>
        <Button as={Link as any} to="/mfg/offer-window" replace variant="info" data-cy="entityDetailsBackButton">
          <FontAwesomeIcon icon="arrow-left" />{' '}
          <span className="d-none d-md-inline">
            <Translate contentKey="entity.action.back">Back</Translate>
          </span>
        </Button>
        &nbsp;
        <Button as={Link as any} to={`/mfg/offer-window/${offerWindowEntity.id}/edit`} replace variant="primary">
          <FontAwesomeIcon icon="pencil-alt" />{' '}
          <span className="d-none d-md-inline">
            <Translate contentKey="entity.action.edit">Edit</Translate>
          </span>
        </Button>
      </Col>
    </Row>
  );
};

export default OfferWindowDetail;
