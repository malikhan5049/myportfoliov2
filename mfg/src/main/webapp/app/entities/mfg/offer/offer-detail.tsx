import React, { useEffect } from 'react';
import { Button, Col, Row } from 'react-bootstrap';
import { TextFormat, Translate } from 'react-jhipster';
import { Link, useParams } from 'react-router';

import { FontAwesomeIcon } from '@fortawesome/react-fontawesome';

import { APP_DATE_FORMAT } from 'app/config/constants';
import { useAppDispatch, useAppSelector } from 'app/config/store';

import { getEntity } from './offer.reducer';

export const OfferDetail = () => {
  const dispatch = useAppDispatch();

  const { id } = useParams<'id'>();

  useEffect(() => {
    dispatch(getEntity(id!));
  }, []);

  const offerEntity = useAppSelector(state => state.mfg.offer.entity);
  return (
    <Row>
      <Col md="8">
        <h2 data-cy="offerDetailsHeading">
          <Translate contentKey="mfgApp.mfgOffer.detail.title">Offer</Translate>
        </h2>
        <dl className="jh-entity-details">
          <dt>
            <span id="id">
              <Translate contentKey="global.field.id">ID</Translate>
            </span>
          </dt>
          <dd>{offerEntity.id}</dd>
          <dt>
            <span id="offerKey">
              <Translate contentKey="mfgApp.mfgOffer.offerKey">Offer Key</Translate>
            </span>
          </dt>
          <dd>{offerEntity.offerKey}</dd>
          <dt>
            <span id="titleEn">
              <Translate contentKey="mfgApp.mfgOffer.titleEn">Title En</Translate>
            </span>
          </dt>
          <dd>{offerEntity.titleEn}</dd>
          <dt>
            <span id="titleAr">
              <Translate contentKey="mfgApp.mfgOffer.titleAr">Title Ar</Translate>
            </span>
          </dt>
          <dd>{offerEntity.titleAr}</dd>
          <dt>
            <span id="summaryEn">
              <Translate contentKey="mfgApp.mfgOffer.summaryEn">Summary En</Translate>
            </span>
          </dt>
          <dd>{offerEntity.summaryEn}</dd>
          <dt>
            <span id="summaryAr">
              <Translate contentKey="mfgApp.mfgOffer.summaryAr">Summary Ar</Translate>
            </span>
          </dt>
          <dd>{offerEntity.summaryAr}</dd>
          <dt>
            <span id="channel">
              <Translate contentKey="mfgApp.mfgOffer.channel">Channel</Translate>
            </span>
          </dt>
          <dd>{offerEntity.channel}</dd>
          <dt>
            <span id="category">
              <Translate contentKey="mfgApp.mfgOffer.category">Category</Translate>
            </span>
          </dt>
          <dd>{offerEntity.category}</dd>
          <dt>
            <span id="condition">
              <Translate contentKey="mfgApp.mfgOffer.condition">Condition</Translate>
            </span>
          </dt>
          <dd>{offerEntity.condition}</dd>
          <dt>
            <span id="price">
              <Translate contentKey="mfgApp.mfgOffer.price">Price</Translate>
            </span>
          </dt>
          <dd>{offerEntity.price}</dd>
          <dt>
            <span id="originalPrice">
              <Translate contentKey="mfgApp.mfgOffer.originalPrice">Original Price</Translate>
            </span>
          </dt>
          <dd>{offerEntity.originalPrice}</dd>
          <dt>
            <span id="currency">
              <Translate contentKey="mfgApp.mfgOffer.currency">Currency</Translate>
            </span>
          </dt>
          <dd>{offerEntity.currency}</dd>
          <dt>
            <span id="externalId">
              <Translate contentKey="mfgApp.mfgOffer.externalId">External Id</Translate>
            </span>
          </dt>
          <dd>{offerEntity.externalId}</dd>
          <dt>
            <span id="status">
              <Translate contentKey="mfgApp.mfgOffer.status">Status</Translate>
            </span>
          </dt>
          <dd>{offerEntity.status}</dd>
          <dt>
            <span id="sourceTier">
              <Translate contentKey="mfgApp.mfgOffer.sourceTier">Source Tier</Translate>
            </span>
          </dt>
          <dd>{offerEntity.sourceTier}</dd>
          <dt>
            <span id="sourceUrl">
              <Translate contentKey="mfgApp.mfgOffer.sourceUrl">Source Url</Translate>
            </span>
          </dt>
          <dd>{offerEntity.sourceUrl}</dd>
          <dt>
            <span id="lastVerifiedAt">
              <Translate contentKey="mfgApp.mfgOffer.lastVerifiedAt">Last Verified At</Translate>
            </span>
          </dt>
          <dd>
            {offerEntity.lastVerifiedAt ? <TextFormat value={offerEntity.lastVerifiedAt} type="date" format={APP_DATE_FORMAT} /> : null}
          </dd>
          <dt>
            <span id="confidence">
              <Translate contentKey="mfgApp.mfgOffer.confidence">Confidence</Translate>
            </span>
          </dt>
          <dd>{offerEntity.confidence}</dd>
          <dt>
            <span id="deepLink">
              <Translate contentKey="mfgApp.mfgOffer.deepLink">Deep Link</Translate>
            </span>
          </dt>
          <dd>{offerEntity.deepLink}</dd>
          <dt>
            <span id="flyerUrl">
              <Translate contentKey="mfgApp.mfgOffer.flyerUrl">Flyer Url</Translate>
            </span>
          </dt>
          <dd>{offerEntity.flyerUrl}</dd>
          <dt>
            <span id="flyerPages">
              <Translate contentKey="mfgApp.mfgOffer.flyerPages">Flyer Pages</Translate>
            </span>
          </dt>
          <dd>{offerEntity.flyerPages}</dd>
          <dt>
            <Translate contentKey="mfgApp.mfgOffer.merchant">Merchant</Translate>
          </dt>
          <dd>{offerEntity.merchant ? offerEntity.merchant.id : ''}</dd>
          <dt>
            <Translate contentKey="mfgApp.mfgOffer.branch">Branch</Translate>
          </dt>
          <dd>{offerEntity.branch ? offerEntity.branch.id : ''}</dd>
        </dl>
        <Button as={Link as any} to="/mfg/offer" replace variant="info" data-cy="entityDetailsBackButton">
          <FontAwesomeIcon icon="arrow-left" />{' '}
          <span className="d-none d-md-inline">
            <Translate contentKey="entity.action.back">Back</Translate>
          </span>
        </Button>
        &nbsp;
        <Button as={Link as any} to={`/mfg/offer/${offerEntity.id}/edit`} replace variant="primary">
          <FontAwesomeIcon icon="pencil-alt" />{' '}
          <span className="d-none d-md-inline">
            <Translate contentKey="entity.action.edit">Edit</Translate>
          </span>
        </Button>
      </Col>
    </Row>
  );
};

export default OfferDetail;
