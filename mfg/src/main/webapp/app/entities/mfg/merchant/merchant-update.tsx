import React, { useEffect } from 'react';
import { Button, Col, Row } from 'react-bootstrap';
import { Translate, ValidatedField, ValidatedForm, translate } from 'react-jhipster';
import { Link, useNavigate, useParams } from 'react-router';

import { FontAwesomeIcon } from '@fortawesome/react-fontawesome';

import { useAppDispatch, useAppSelector } from 'app/config/store';
import { OfferCategory } from 'app/shared/model/enumerations/offer-category.model';

import { createEntity, getEntity, reset, updateEntity } from './merchant.reducer';

export const MerchantUpdate = () => {
  const dispatch = useAppDispatch();

  const navigate = useNavigate();

  const { id } = useParams<'id'>();
  const isNew = id === undefined;

  const merchantEntity = useAppSelector(state => state.mfg.merchant.entity);
  const loading = useAppSelector(state => state.mfg.merchant.loading);
  const updating = useAppSelector(state => state.mfg.merchant.updating);
  const updateSuccess = useAppSelector(state => state.mfg.merchant.updateSuccess);
  const offerCategoryValues = Object.keys(OfferCategory);

  const handleClose = () => {
    navigate(`/mfg/merchant${location.search}`);
  };

  useEffect(() => {
    if (isNew) {
      dispatch(reset());
    } else {
      dispatch(getEntity(id));
    }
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

    const entity = {
      ...merchantEntity,
      ...values,
    };

    if (isNew) {
      dispatch(createEntity(entity));
    } else {
      dispatch(updateEntity(entity));
    }
  };

  const defaultValues = () =>
    isNew
      ? {}
      : {
          category: 'DINING',
          ...merchantEntity,
        };

  return (
    <div>
      <Row className="justify-content-center">
        <Col md="8">
          <h2 id="mfgApp.mfgMerchant.home.createOrEditLabel" data-cy="MerchantCreateUpdateHeading">
            <Translate contentKey="mfgApp.mfgMerchant.home.createOrEditLabel">Create or edit a Merchant</Translate>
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
                  id="merchant-id"
                  label={translate('global.field.id')}
                  validate={{ required: true }}
                />
              )}
              <ValidatedField
                label={translate('mfgApp.mfgMerchant.nameEn')}
                id="merchant-nameEn"
                name="nameEn"
                data-cy="nameEn"
                type="text"
                validate={{
                  required: { value: true, message: translate('entity.validation.required') },
                }}
              />
              <ValidatedField
                label={translate('mfgApp.mfgMerchant.nameAr')}
                id="merchant-nameAr"
                name="nameAr"
                data-cy="nameAr"
                type="text"
              />
              <ValidatedField
                label={translate('mfgApp.mfgMerchant.slug')}
                id="merchant-slug"
                name="slug"
                data-cy="slug"
                type="text"
                validate={{
                  required: { value: true, message: translate('entity.validation.required') },
                }}
              />
              <ValidatedField
                label={translate('mfgApp.mfgMerchant.category')}
                id="merchant-category"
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
              <ValidatedField label={translate('mfgApp.mfgMerchant.logo')} id="merchant-logo" name="logo" data-cy="logo" type="text" />
              <ValidatedField
                label={translate('mfgApp.mfgMerchant.website')}
                id="merchant-website"
                name="website"
                data-cy="website"
                type="text"
              />
              <ValidatedField label={translate('mfgApp.mfgMerchant.phone')} id="merchant-phone" name="phone" data-cy="phone" type="text" />
              <ValidatedField
                label={translate('mfgApp.mfgMerchant.appUrl')}
                id="merchant-appUrl"
                name="appUrl"
                data-cy="appUrl"
                type="text"
              />
              <Button as={Link as any} id="cancel-save" data-cy="entityCreateCancelButton" to="/mfg/merchant" replace variant="info">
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

export default MerchantUpdate;
