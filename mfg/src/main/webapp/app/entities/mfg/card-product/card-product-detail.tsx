import React, { useEffect } from 'react';
import { Button, Col, Row } from 'react-bootstrap';
import { Translate } from 'react-jhipster';
import { Link, useParams } from 'react-router';

import { FontAwesomeIcon } from '@fortawesome/react-fontawesome';

import { useAppDispatch, useAppSelector } from 'app/config/store';

import { getEntity } from './card-product.reducer';

export const CardProductDetail = () => {
  const dispatch = useAppDispatch();

  const { id } = useParams<'id'>();

  useEffect(() => {
    dispatch(getEntity(id!));
  }, []);

  const cardProductEntity = useAppSelector(state => state.mfg.cardProduct.entity);
  return (
    <Row>
      <Col md="8">
        <h2 data-cy="cardProductDetailsHeading">
          <Translate contentKey="mfgApp.mfgCardProduct.detail.title">CardProduct</Translate>
        </h2>
        <dl className="jh-entity-details">
          <dt>
            <span id="id">
              <Translate contentKey="global.field.id">ID</Translate>
            </span>
          </dt>
          <dd>{cardProductEntity.id}</dd>
          <dt>
            <span id="issuer">
              <Translate contentKey="mfgApp.mfgCardProduct.issuer">Issuer</Translate>
            </span>
          </dt>
          <dd>{cardProductEntity.issuer}</dd>
          <dt>
            <span id="name">
              <Translate contentKey="mfgApp.mfgCardProduct.name">Name</Translate>
            </span>
          </dt>
          <dd>{cardProductEntity.name}</dd>
          <dt>
            <span id="network">
              <Translate contentKey="mfgApp.mfgCardProduct.network">Network</Translate>
            </span>
          </dt>
          <dd>{cardProductEntity.network}</dd>
          <dt>
            <span id="type">
              <Translate contentKey="mfgApp.mfgCardProduct.type">Type</Translate>
            </span>
          </dt>
          <dd>{cardProductEntity.type}</dd>
          <dt>
            <span id="tier">
              <Translate contentKey="mfgApp.mfgCardProduct.tier">Tier</Translate>
            </span>
          </dt>
          <dd>{cardProductEntity.tier}</dd>
          <dt>
            <span id="imageUrl">
              <Translate contentKey="mfgApp.mfgCardProduct.imageUrl">Image Url</Translate>
            </span>
          </dt>
          <dd>{cardProductEntity.imageUrl}</dd>
        </dl>
        <Button as={Link as any} to="/mfg/card-product" replace variant="info" data-cy="entityDetailsBackButton">
          <FontAwesomeIcon icon="arrow-left" />{' '}
          <span className="d-none d-md-inline">
            <Translate contentKey="entity.action.back">Back</Translate>
          </span>
        </Button>
        &nbsp;
        <Button as={Link as any} to={`/mfg/card-product/${cardProductEntity.id}/edit`} replace variant="primary">
          <FontAwesomeIcon icon="pencil-alt" />{' '}
          <span className="d-none d-md-inline">
            <Translate contentKey="entity.action.edit">Edit</Translate>
          </span>
        </Button>
      </Col>
    </Row>
  );
};

export default CardProductDetail;
