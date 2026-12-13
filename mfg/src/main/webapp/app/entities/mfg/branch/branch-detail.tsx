import React, { useEffect } from 'react';
import { Button, Col, Row } from 'react-bootstrap';
import { TextFormat, Translate } from 'react-jhipster';
import { Link, useParams } from 'react-router';

import { FontAwesomeIcon } from '@fortawesome/react-fontawesome';

import { APP_DATE_FORMAT } from 'app/config/constants';
import { useAppDispatch, useAppSelector } from 'app/config/store';

import { getEntity } from './branch.reducer';

export const BranchDetail = () => {
  const dispatch = useAppDispatch();

  const { id } = useParams<'id'>();

  useEffect(() => {
    dispatch(getEntity(id!));
  }, []);

  const branchEntity = useAppSelector(state => state.mfg.branch.entity);
  return (
    <Row>
      <Col md="8">
        <h2 data-cy="branchDetailsHeading">
          <Translate contentKey="mfgApp.mfgBranch.detail.title">Branch</Translate>
        </h2>
        <dl className="jh-entity-details">
          <dt>
            <span id="id">
              <Translate contentKey="global.field.id">ID</Translate>
            </span>
          </dt>
          <dd>{branchEntity.id}</dd>
          <dt>
            <span id="addressEn">
              <Translate contentKey="mfgApp.mfgBranch.addressEn">Address En</Translate>
            </span>
          </dt>
          <dd>{branchEntity.addressEn}</dd>
          <dt>
            <span id="addressAr">
              <Translate contentKey="mfgApp.mfgBranch.addressAr">Address Ar</Translate>
            </span>
          </dt>
          <dd>{branchEntity.addressAr}</dd>
          <dt>
            <span id="city">
              <Translate contentKey="mfgApp.mfgBranch.city">City</Translate>
            </span>
          </dt>
          <dd>{branchEntity.city}</dd>
          <dt>
            <span id="latitude">
              <Translate contentKey="mfgApp.mfgBranch.latitude">Latitude</Translate>
            </span>
          </dt>
          <dd>{branchEntity.latitude}</dd>
          <dt>
            <span id="longitude">
              <Translate contentKey="mfgApp.mfgBranch.longitude">Longitude</Translate>
            </span>
          </dt>
          <dd>{branchEntity.longitude}</dd>
          <dt>
            <span id="placeId">
              <Translate contentKey="mfgApp.mfgBranch.placeId">Place Id</Translate>
            </span>
          </dt>
          <dd>{branchEntity.placeId}</dd>
          <dt>
            <span id="hours">
              <Translate contentKey="mfgApp.mfgBranch.hours">Hours</Translate>
            </span>
          </dt>
          <dd>{branchEntity.hours}</dd>
          <dt>
            <span id="verifiedAt">
              <Translate contentKey="mfgApp.mfgBranch.verifiedAt">Verified At</Translate>
            </span>
          </dt>
          <dd>{branchEntity.verifiedAt ? <TextFormat value={branchEntity.verifiedAt} type="date" format={APP_DATE_FORMAT} /> : null}</dd>
          <dt>
            <Translate contentKey="mfgApp.mfgBranch.merchant">Merchant</Translate>
          </dt>
          <dd>{branchEntity.merchant ? branchEntity.merchant.id : ''}</dd>
        </dl>
        <Button as={Link as any} to="/mfg/branch" replace variant="info" data-cy="entityDetailsBackButton">
          <FontAwesomeIcon icon="arrow-left" />{' '}
          <span className="d-none d-md-inline">
            <Translate contentKey="entity.action.back">Back</Translate>
          </span>
        </Button>
        &nbsp;
        <Button as={Link as any} to={`/mfg/branch/${branchEntity.id}/edit`} replace variant="primary">
          <FontAwesomeIcon icon="pencil-alt" />{' '}
          <span className="d-none d-md-inline">
            <Translate contentKey="entity.action.edit">Edit</Translate>
          </span>
        </Button>
      </Col>
    </Row>
  );
};

export default BranchDetail;
