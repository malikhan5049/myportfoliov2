import React, { useEffect } from 'react';
import { Button, Col, Row } from 'react-bootstrap';
import { Translate } from 'react-jhipster';
import { Link, useParams } from 'react-router';

import { FontAwesomeIcon } from '@fortawesome/react-fontawesome';

import { useAppDispatch, useAppSelector } from 'app/config/store';

import { getEntity } from './merchant.reducer';

export const MerchantDetail = () => {
  const dispatch = useAppDispatch();

  const { id } = useParams<'id'>();

  useEffect(() => {
    dispatch(getEntity(id!));
  }, []);

  const merchantEntity = useAppSelector(state => state.mfg.merchant.entity);
  return (
    <Row>
      <Col md="8">
        <h2 data-cy="merchantDetailsHeading">
          <Translate contentKey="mfgApp.mfgMerchant.detail.title">Merchant</Translate>
        </h2>
        <dl className="jh-entity-details">
          <dt>
            <span id="id">
              <Translate contentKey="global.field.id">ID</Translate>
            </span>
          </dt>
          <dd>{merchantEntity.id}</dd>
          <dt>
            <span id="nameEn">
              <Translate contentKey="mfgApp.mfgMerchant.nameEn">Name En</Translate>
            </span>
          </dt>
          <dd>{merchantEntity.nameEn}</dd>
          <dt>
            <span id="nameAr">
              <Translate contentKey="mfgApp.mfgMerchant.nameAr">Name Ar</Translate>
            </span>
          </dt>
          <dd>{merchantEntity.nameAr}</dd>
          <dt>
            <span id="slug">
              <Translate contentKey="mfgApp.mfgMerchant.slug">Slug</Translate>
            </span>
          </dt>
          <dd>{merchantEntity.slug}</dd>
          <dt>
            <span id="category">
              <Translate contentKey="mfgApp.mfgMerchant.category">Category</Translate>
            </span>
          </dt>
          <dd>{merchantEntity.category}</dd>
          <dt>
            <span id="logo">
              <Translate contentKey="mfgApp.mfgMerchant.logo">Logo</Translate>
            </span>
          </dt>
          <dd>{merchantEntity.logo}</dd>
          <dt>
            <span id="website">
              <Translate contentKey="mfgApp.mfgMerchant.website">Website</Translate>
            </span>
          </dt>
          <dd>{merchantEntity.website}</dd>
          <dt>
            <span id="phone">
              <Translate contentKey="mfgApp.mfgMerchant.phone">Phone</Translate>
            </span>
          </dt>
          <dd>{merchantEntity.phone}</dd>
          <dt>
            <span id="appUrl">
              <Translate contentKey="mfgApp.mfgMerchant.appUrl">App Url</Translate>
            </span>
          </dt>
          <dd>{merchantEntity.appUrl}</dd>
        </dl>
        <Button as={Link as any} to="/mfg/merchant" replace variant="info" data-cy="entityDetailsBackButton">
          <FontAwesomeIcon icon="arrow-left" />{' '}
          <span className="d-none d-md-inline">
            <Translate contentKey="entity.action.back">Back</Translate>
          </span>
        </Button>
        &nbsp;
        <Button as={Link as any} to={`/mfg/merchant/${merchantEntity.id}/edit`} replace variant="primary">
          <FontAwesomeIcon icon="pencil-alt" />{' '}
          <span className="d-none d-md-inline">
            <Translate contentKey="entity.action.edit">Edit</Translate>
          </span>
        </Button>
      </Col>
    </Row>
  );
};

export default MerchantDetail;
