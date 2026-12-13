import React, { useEffect } from 'react';
import { Button, Col, FormText, Row } from 'react-bootstrap';
import { Translate, ValidatedField, ValidatedForm, translate } from 'react-jhipster';
import { Link, useNavigate, useParams } from 'react-router';

import { FontAwesomeIcon } from '@fortawesome/react-fontawesome';

import { useAppDispatch, useAppSelector } from 'app/config/store';
import { getEntities as getBranches } from 'app/entities/mfg/branch/branch.reducer';
import { getEntities as getMerchants } from 'app/entities/mfg/merchant/merchant.reducer';
import { OfferCategory } from 'app/shared/model/enumerations/offer-category.model';
import { OfferChannel } from 'app/shared/model/enumerations/offer-channel.model';
import { OfferCondition } from 'app/shared/model/enumerations/offer-condition.model';
import { OfferConfidence } from 'app/shared/model/enumerations/offer-confidence.model';
import { OfferStatus } from 'app/shared/model/enumerations/offer-status.model';
import { SourceTier } from 'app/shared/model/enumerations/source-tier.model';
import { convertDateTimeFromServer, convertDateTimeToServer, displayDefaultDateTime } from 'app/shared/util/date-utils';

import { createEntity, getEntity, reset, updateEntity } from './offer.reducer';

export const OfferUpdate = () => {
  const dispatch = useAppDispatch();

  const navigate = useNavigate();

  const { id } = useParams<'id'>();
  const isNew = id === undefined;

  const merchants = useAppSelector(state => state.mfg.merchant.entities);
  const branches = useAppSelector(state => state.mfg.branch.entities);
  const offerEntity = useAppSelector(state => state.mfg.offer.entity);
  const loading = useAppSelector(state => state.mfg.offer.loading);
  const updating = useAppSelector(state => state.mfg.offer.updating);
  const updateSuccess = useAppSelector(state => state.mfg.offer.updateSuccess);
  const offerChannelValues = Object.keys(OfferChannel);
  const offerCategoryValues = Object.keys(OfferCategory);
  const offerConditionValues = Object.keys(OfferCondition);
  const offerStatusValues = Object.keys(OfferStatus);
  const sourceTierValues = Object.keys(SourceTier);
  const offerConfidenceValues = Object.keys(OfferConfidence);

  const handleClose = () => {
    navigate(`/mfg/offer${location.search}`);
  };

  useEffect(() => {
    if (isNew) {
      dispatch(reset());
    } else {
      dispatch(getEntity(id));
    }

    dispatch(getMerchants({}));
    dispatch(getBranches({}));
  }, []);

  useEffect(() => {
    if (updateSuccess) {
      handleClose();
    }
  }, [updateSuccess]);

  const saveEntity = values => {
    if (values.id !== undefined && typeof values.id !== 'number') {
      values.id = Number(values.id);
    }
    if (values.price !== undefined && typeof values.price !== 'number') {
      values.price = Number(values.price);
    }
    if (values.originalPrice !== undefined && typeof values.originalPrice !== 'number') {
      values.originalPrice = Number(values.originalPrice);
    }
    values.lastVerifiedAt = convertDateTimeToServer(values.lastVerifiedAt);
    if (values.flyerPages !== undefined && typeof values.flyerPages !== 'number') {
      values.flyerPages = Number(values.flyerPages);
    }

    const entity = {
      ...offerEntity,
      ...values,
      merchant: merchants.find(it => it.id.toString() === values.merchant?.toString()),
      branch: branches.find(it => it.id.toString() === values.branch?.toString()),
    };

    if (isNew) {
      dispatch(createEntity(entity));
    } else {
      dispatch(updateEntity(entity));
    }
  };

  const defaultValues = () =>
    isNew
      ? {
          lastVerifiedAt: displayDefaultDateTime(),
        }
      : {
          channel: 'IN_STORE',
          category: 'DINING',
          condition: 'NEW',
          status: 'ACTIVE',
          sourceTier: 'SEED',
          confidence: 'HIGH',
          ...offerEntity,
          lastVerifiedAt: convertDateTimeFromServer(offerEntity.lastVerifiedAt),
          merchant: offerEntity?.merchant?.id,
          branch: offerEntity?.branch?.id,
        };

  return (
    <div>
      <Row className="justify-content-center">
        <Col md="8">
          <h2 id="mfgApp.mfgOffer.home.createOrEditLabel" data-cy="OfferCreateUpdateHeading">
            <Translate contentKey="mfgApp.mfgOffer.home.createOrEditLabel">Create or edit a Offer</Translate>
          </h2>
        </Col>
      </Row>
      <Row className="justify-content-center">
        <Col md="8">
          {loading ? (
            <p>Loading...</p>
          ) : (
            <ValidatedForm mode="all" defaultValues={defaultValues()} onSubmit={saveEntity}>
              {!isNew && (
                <ValidatedField
                  name="id"
                  required
                  readOnly
                  id="offer-id"
                  label={translate('global.field.id')}
                  validate={{ required: true }}
                />
              )}
              <ValidatedField
                label={translate('mfgApp.mfgOffer.offerKey')}
                id="offer-offerKey"
                name="offerKey"
                data-cy="offerKey"
                type="text"
                validate={{
                  required: { value: true, message: translate('entity.validation.required') },
                }}
              />
              <ValidatedField
                label={translate('mfgApp.mfgOffer.titleEn')}
                id="offer-titleEn"
                name="titleEn"
                data-cy="titleEn"
                type="text"
                validate={{
                  required: { value: true, message: translate('entity.validation.required') },
                }}
              />
              <ValidatedField
                label={translate('mfgApp.mfgOffer.titleAr')}
                id="offer-titleAr"
                name="titleAr"
                data-cy="titleAr"
                type="text"
              />
              <ValidatedField
                label={translate('mfgApp.mfgOffer.summaryEn')}
                id="offer-summaryEn"
                name="summaryEn"
                data-cy="summaryEn"
                type="text"
              />
              <ValidatedField
                label={translate('mfgApp.mfgOffer.summaryAr')}
                id="offer-summaryAr"
                name="summaryAr"
                data-cy="summaryAr"
                type="text"
              />
              <ValidatedField
                label={translate('mfgApp.mfgOffer.channel')}
                id="offer-channel"
                name="channel"
                data-cy="channel"
                type="select"
              >
                {offerChannelValues.map(offerChannel => (
                  <option value={offerChannel} key={offerChannel}>
                    {translate(`mfgApp.OfferChannel.${offerChannel}`)}
                  </option>
                ))}
              </ValidatedField>
              <ValidatedField
                label={translate('mfgApp.mfgOffer.category')}
                id="offer-category"
                name="category"
                data-cy="category"
                type="select"
              >
                {offerCategoryValues.map(offerCategory => (
                  <option value={offerCategory} key={offerCategory}>
                    {translate(`mfgApp.OfferCategory.${offerCategory}`)}
                  </option>
                ))}
              </ValidatedField>
              <ValidatedField
                label={translate('mfgApp.mfgOffer.condition')}
                id="offer-condition"
                name="condition"
                data-cy="condition"
                type="select"
              >
                {offerConditionValues.map(offerCondition => (
                  <option value={offerCondition} key={offerCondition}>
                    {translate(`mfgApp.OfferCondition.${offerCondition}`)}
                  </option>
                ))}
              </ValidatedField>
              <ValidatedField label={translate('mfgApp.mfgOffer.price')} id="offer-price" name="price" data-cy="price" type="text" />
              <ValidatedField
                label={translate('mfgApp.mfgOffer.originalPrice')}
                id="offer-originalPrice"
                name="originalPrice"
                data-cy="originalPrice"
                type="text"
              />
              <ValidatedField
                label={translate('mfgApp.mfgOffer.currency')}
                id="offer-currency"
                name="currency"
                data-cy="currency"
                type="text"
              />
              <ValidatedField
                label={translate('mfgApp.mfgOffer.externalId')}
                id="offer-externalId"
                name="externalId"
                data-cy="externalId"
                type="text"
              />
              <ValidatedField label={translate('mfgApp.mfgOffer.status')} id="offer-status" name="status" data-cy="status" type="select">
                {offerStatusValues.map(offerStatus => (
                  <option value={offerStatus} key={offerStatus}>
                    {translate(`mfgApp.OfferStatus.${offerStatus}`)}
                  </option>
                ))}
              </ValidatedField>
              <ValidatedField
                label={translate('mfgApp.mfgOffer.sourceTier')}
                id="offer-sourceTier"
                name="sourceTier"
                data-cy="sourceTier"
                type="select"
              >
                {sourceTierValues.map(sourceTier => (
                  <option value={sourceTier} key={sourceTier}>
                    {translate(`mfgApp.SourceTier.${sourceTier}`)}
                  </option>
                ))}
              </ValidatedField>
              <ValidatedField
                label={translate('mfgApp.mfgOffer.sourceUrl')}
                id="offer-sourceUrl"
                name="sourceUrl"
                data-cy="sourceUrl"
                type="text"
                validate={{
                  required: { value: true, message: translate('entity.validation.required') },
                }}
              />
              <ValidatedField
                label={translate('mfgApp.mfgOffer.lastVerifiedAt')}
                id="offer-lastVerifiedAt"
                name="lastVerifiedAt"
                data-cy="lastVerifiedAt"
                type="datetime-local"
                placeholder="YYYY-MM-DD HH:mm"
                validate={{
                  required: { value: true, message: translate('entity.validation.required') },
                }}
              />
              <ValidatedField
                label={translate('mfgApp.mfgOffer.confidence')}
                id="offer-confidence"
                name="confidence"
                data-cy="confidence"
                type="select"
              >
                {offerConfidenceValues.map(offerConfidence => (
                  <option value={offerConfidence} key={offerConfidence}>
                    {translate(`mfgApp.OfferConfidence.${offerConfidence}`)}
                  </option>
                ))}
              </ValidatedField>
              <ValidatedField
                label={translate('mfgApp.mfgOffer.deepLink')}
                id="offer-deepLink"
                name="deepLink"
                data-cy="deepLink"
                type="text"
              />
              <ValidatedField
                label={translate('mfgApp.mfgOffer.flyerUrl')}
                id="offer-flyerUrl"
                name="flyerUrl"
                data-cy="flyerUrl"
                type="text"
              />
              <ValidatedField
                label={translate('mfgApp.mfgOffer.flyerPages')}
                id="offer-flyerPages"
                name="flyerPages"
                data-cy="flyerPages"
                type="text"
              />
              <ValidatedField
                id="offer-merchant"
                name="merchant"
                data-cy="merchant"
                label={translate('mfgApp.mfgOffer.merchant')}
                type="select"
                required
              >
                <option value="" key="0" />
                {merchants
                  ? merchants.map(otherEntity => (
                      <option value={otherEntity.id} key={otherEntity.id}>
                        {otherEntity.id}
                      </option>
                    ))
                  : null}
              </ValidatedField>
              <FormText>
                <Translate contentKey="entity.validation.required">This field is required.</Translate>
              </FormText>
              <ValidatedField id="offer-branch" name="branch" data-cy="branch" label={translate('mfgApp.mfgOffer.branch')} type="select">
                <option value="" key="0" />
                {branches
                  ? branches.map(otherEntity => (
                      <option value={otherEntity.id} key={otherEntity.id}>
                        {otherEntity.id}
                      </option>
                    ))
                  : null}
              </ValidatedField>
              <Button as={Link as any} id="cancel-save" data-cy="entityCreateCancelButton" to="/mfg/offer" replace variant="info">
                <FontAwesomeIcon icon="arrow-left" />
                &nbsp;
                <span className="d-none d-md-inline">
                  <Translate contentKey="entity.action.back">Back</Translate>
                </span>
              </Button>
              &nbsp;
              <Button variant="primary" id="save-entity" data-cy="entityCreateSaveButton" type="submit" disabled={updating}>
                <FontAwesomeIcon icon="save" />
                &nbsp;
                <Translate contentKey="entity.action.save">Save</Translate>
              </Button>
            </ValidatedForm>
          )}
        </Col>
      </Row>
    </div>
  );
};

export default OfferUpdate;
