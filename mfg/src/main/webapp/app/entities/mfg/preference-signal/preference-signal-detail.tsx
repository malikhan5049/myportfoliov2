import React, { useEffect } from 'react';
import { Button, Col, Row } from 'react-bootstrap';
import { TextFormat, Translate } from 'react-jhipster';
import { Link, useParams } from 'react-router';

import { FontAwesomeIcon } from '@fortawesome/react-fontawesome';

import { APP_DATE_FORMAT } from 'app/config/constants';
import { useAppDispatch, useAppSelector } from 'app/config/store';

import { getEntity } from './preference-signal.reducer';

export const PreferenceSignalDetail = () => {
  const dispatch = useAppDispatch();

  const { id } = useParams<'id'>();

  useEffect(() => {
    dispatch(getEntity(id!));
  }, []);

  const preferenceSignalEntity = useAppSelector(state => state.mfg.preferenceSignal.entity);
  return (
    <Row>
      <Col md="8">
        <h2 data-cy="preferenceSignalDetailsHeading">
          <Translate contentKey="mfgApp.mfgPreferenceSignal.detail.title">PreferenceSignal</Translate>
        </h2>
        <dl className="jh-entity-details">
          <dt>
            <span id="id">
              <Translate contentKey="global.field.id">ID</Translate>
            </span>
          </dt>
          <dd>{preferenceSignalEntity.id}</dd>
          <dt>
            <span id="userKey">
              <Translate contentKey="mfgApp.mfgPreferenceSignal.userKey">User Key</Translate>
            </span>
          </dt>
          <dd>{preferenceSignalEntity.userKey}</dd>
          <dt>
            <span id="category">
              <Translate contentKey="mfgApp.mfgPreferenceSignal.category">Category</Translate>
            </span>
          </dt>
          <dd>{preferenceSignalEntity.category}</dd>
          <dt>
            <span id="attribute">
              <Translate contentKey="mfgApp.mfgPreferenceSignal.attribute">Attribute</Translate>
            </span>
          </dt>
          <dd>{preferenceSignalEntity.attribute}</dd>
          <dt>
            <span id="weight">
              <Translate contentKey="mfgApp.mfgPreferenceSignal.weight">Weight</Translate>
            </span>
          </dt>
          <dd>{preferenceSignalEntity.weight}</dd>
          <dt>
            <span id="updatedAt">
              <Translate contentKey="mfgApp.mfgPreferenceSignal.updatedAt">Updated At</Translate>
            </span>
          </dt>
          <dd>
            {preferenceSignalEntity.updatedAt ? (
              <TextFormat value={preferenceSignalEntity.updatedAt} type="date" format={APP_DATE_FORMAT} />
            ) : null}
          </dd>
          <dt>
            <Translate contentKey="mfgApp.mfgPreferenceSignal.merchant">Merchant</Translate>
          </dt>
          <dd>{preferenceSignalEntity.merchant ? preferenceSignalEntity.merchant.id : ''}</dd>
        </dl>
        <Button as={Link as any} to="/mfg/preference-signal" replace variant="info" data-cy="entityDetailsBackButton">
          <FontAwesomeIcon icon="arrow-left" />{' '}
          <span className="d-none d-md-inline">
            <Translate contentKey="entity.action.back">Back</Translate>
          </span>
        </Button>
        &nbsp;
        <Button as={Link as any} to={`/mfg/preference-signal/${preferenceSignalEntity.id}/edit`} replace variant="primary">
          <FontAwesomeIcon icon="pencil-alt" />{' '}
          <span className="d-none d-md-inline">
            <Translate contentKey="entity.action.edit">Edit</Translate>
          </span>
        </Button>
      </Col>
    </Row>
  );
};

export default PreferenceSignalDetail;
