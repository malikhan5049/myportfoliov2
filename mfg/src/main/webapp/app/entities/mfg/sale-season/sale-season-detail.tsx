import React, { useEffect } from 'react';
import { Button, Col, Row } from 'react-bootstrap';
import { TextFormat, Translate } from 'react-jhipster';
import { Link, useParams } from 'react-router';

import { FontAwesomeIcon } from '@fortawesome/react-fontawesome';

import { APP_LOCAL_DATE_FORMAT } from 'app/config/constants';
import { useAppDispatch, useAppSelector } from 'app/config/store';

import { getEntity } from './sale-season.reducer';

export const SaleSeasonDetail = () => {
  const dispatch = useAppDispatch();

  const { id } = useParams<'id'>();

  useEffect(() => {
    dispatch(getEntity(id!));
  }, []);

  const saleSeasonEntity = useAppSelector(state => state.mfg.saleSeason.entity);
  return (
    <Row>
      <Col md="8">
        <h2 data-cy="saleSeasonDetailsHeading">
          <Translate contentKey="mfgApp.mfgSaleSeason.detail.title">SaleSeason</Translate>
        </h2>
        <dl className="jh-entity-details">
          <dt>
            <span id="id">
              <Translate contentKey="global.field.id">ID</Translate>
            </span>
          </dt>
          <dd>{saleSeasonEntity.id}</dd>
          <dt>
            <span id="key">
              <Translate contentKey="mfgApp.mfgSaleSeason.key">Key</Translate>
            </span>
          </dt>
          <dd>{saleSeasonEntity.key}</dd>
          <dt>
            <span id="nameEn">
              <Translate contentKey="mfgApp.mfgSaleSeason.nameEn">Name En</Translate>
            </span>
          </dt>
          <dd>{saleSeasonEntity.nameEn}</dd>
          <dt>
            <span id="nameAr">
              <Translate contentKey="mfgApp.mfgSaleSeason.nameAr">Name Ar</Translate>
            </span>
          </dt>
          <dd>{saleSeasonEntity.nameAr}</dd>
          <dt>
            <span id="startDate">
              <Translate contentKey="mfgApp.mfgSaleSeason.startDate">Start Date</Translate>
            </span>
          </dt>
          <dd>
            {saleSeasonEntity.startDate ? (
              <TextFormat value={saleSeasonEntity.startDate} type="date" format={APP_LOCAL_DATE_FORMAT} />
            ) : null}
          </dd>
          <dt>
            <span id="endDate">
              <Translate contentKey="mfgApp.mfgSaleSeason.endDate">End Date</Translate>
            </span>
          </dt>
          <dd>
            {saleSeasonEntity.endDate ? <TextFormat value={saleSeasonEntity.endDate} type="date" format={APP_LOCAL_DATE_FORMAT} /> : null}
          </dd>
          <dt>
            <span id="region">
              <Translate contentKey="mfgApp.mfgSaleSeason.region">Region</Translate>
            </span>
          </dt>
          <dd>{saleSeasonEntity.region}</dd>
        </dl>
        <Button as={Link as any} to="/mfg/sale-season" replace variant="info" data-cy="entityDetailsBackButton">
          <FontAwesomeIcon icon="arrow-left" />{' '}
          <span className="d-none d-md-inline">
            <Translate contentKey="entity.action.back">Back</Translate>
          </span>
        </Button>
        &nbsp;
        <Button as={Link as any} to={`/mfg/sale-season/${saleSeasonEntity.id}/edit`} replace variant="primary">
          <FontAwesomeIcon icon="pencil-alt" />{' '}
          <span className="d-none d-md-inline">
            <Translate contentKey="entity.action.edit">Edit</Translate>
          </span>
        </Button>
      </Col>
    </Row>
  );
};

export default SaleSeasonDetail;
