import React, { useEffect } from 'react';
import { Button, Col, FormText, Row } from 'react-bootstrap';
import { Translate, ValidatedField, ValidatedForm, translate } from 'react-jhipster';
import { Link, useNavigate, useParams } from 'react-router';

import { FontAwesomeIcon } from '@fortawesome/react-fontawesome';

import { useAppDispatch, useAppSelector } from 'app/config/store';
import { getEntities as getCardProducts } from 'app/entities/mfg/card-product/card-product.reducer';
import { getEntities as getMembershipProgrammes } from 'app/entities/mfg/membership-programme/membership-programme.reducer';
import { getEntities as getOffers } from 'app/entities/mfg/offer/offer.reducer';
import { EligibilityKind } from 'app/shared/model/enumerations/eligibility-kind.model';

import { createEntity, getEntity, reset, updateEntity } from './eligibility-rule.reducer';

export const EligibilityRuleUpdate = () => {
  const dispatch = useAppDispatch();

  const navigate = useNavigate();

  const { id } = useParams<'id'>();
  const isNew = id === undefined;

  const offers = useAppSelector(state => state.mfg.offer.entities);
  const cardProducts = useAppSelector(state => state.mfg.cardProduct.entities);
  const membershipProgrammes = useAppSelector(state => state.mfg.membershipProgramme.entities);
  const eligibilityRuleEntity = useAppSelector(state => state.mfg.eligibilityRule.entity);
  const loading = useAppSelector(state => state.mfg.eligibilityRule.loading);
  const updating = useAppSelector(state => state.mfg.eligibilityRule.updating);
  const updateSuccess = useAppSelector(state => state.mfg.eligibilityRule.updateSuccess);
  const eligibilityKindValues = Object.keys(EligibilityKind);

  const handleClose = () => {
    navigate(`/mfg/eligibility-rule${location.search}`);
  };

  useEffect(() => {
    if (isNew) {
      dispatch(reset());
    } else {
      dispatch(getEntity(id));
    }

    dispatch(getOffers({}));
    dispatch(getCardProducts({}));
    dispatch(getMembershipProgrammes({}));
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
      ...eligibilityRuleEntity,
      ...values,
      offer: offers.find(it => it.id.toString() === values.offer?.toString()),
      cardProduct: cardProducts.find(it => it.id.toString() === values.cardProduct?.toString()),
      programme: membershipProgrammes.find(it => it.id.toString() === values.programme?.toString()),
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
          kind: 'NONE',
          ...eligibilityRuleEntity,
          offer: eligibilityRuleEntity?.offer?.id,
          cardProduct: eligibilityRuleEntity?.cardProduct?.id,
          programme: eligibilityRuleEntity?.programme?.id,
        };

  return (
    <div>
      <Row className="justify-content-center">
        <Col md="8">
          <h2 id="mfgApp.mfgEligibilityRule.home.createOrEditLabel" data-cy="EligibilityRuleCreateUpdateHeading">
            <Translate contentKey="mfgApp.mfgEligibilityRule.home.createOrEditLabel">Create or edit a EligibilityRule</Translate>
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
                  id="eligibility-rule-id"
                  label={translate('global.field.id')}
                  validate={{ required: true }}
                />
              )}
              <ValidatedField
                label={translate('mfgApp.mfgEligibilityRule.kind')}
                id="eligibility-rule-kind"
                name="kind"
                data-cy="kind"
                type="select"
              >
                {eligibilityKindValues.map(eligibilityKind => (
                  <option value={eligibilityKind} key={eligibilityKind}>
                    {translate(`mfgApp.EligibilityKind.${eligibilityKind}`)}
                  </option>
                ))}
              </ValidatedField>
              <ValidatedField
                label={translate('mfgApp.mfgEligibilityRule.textEn')}
                id="eligibility-rule-textEn"
                name="textEn"
                data-cy="textEn"
                type="text"
              />
              <ValidatedField
                label={translate('mfgApp.mfgEligibilityRule.textAr')}
                id="eligibility-rule-textAr"
                name="textAr"
                data-cy="textAr"
                type="text"
              />
              <ValidatedField
                id="eligibility-rule-offer"
                name="offer"
                data-cy="offer"
                label={translate('mfgApp.mfgEligibilityRule.offer')}
                type="select"
                required
              >
                <option value="" key="0" />
                {offers
                  ? offers.map(otherEntity => (
                      <option value={otherEntity.id} key={otherEntity.id}>
                        {otherEntity.id}
                      </option>
                    ))
                  : null}
              </ValidatedField>
              <FormText>
                <Translate contentKey="entity.validation.required">This field is required.</Translate>
              </FormText>
              <ValidatedField
                id="eligibility-rule-cardProduct"
                name="cardProduct"
                data-cy="cardProduct"
                label={translate('mfgApp.mfgEligibilityRule.cardProduct')}
                type="select"
              >
                <option value="" key="0" />
                {cardProducts
                  ? cardProducts.map(otherEntity => (
                      <option value={otherEntity.id} key={otherEntity.id}>
                        {otherEntity.id}
                      </option>
                    ))
                  : null}
              </ValidatedField>
              <ValidatedField
                id="eligibility-rule-programme"
                name="programme"
                data-cy="programme"
                label={translate('mfgApp.mfgEligibilityRule.programme')}
                type="select"
              >
                <option value="" key="0" />
                {membershipProgrammes
                  ? membershipProgrammes.map(otherEntity => (
                      <option value={otherEntity.id} key={otherEntity.id}>
                        {otherEntity.id}
                      </option>
                    ))
                  : null}
              </ValidatedField>
              <Button
                as={Link as any}
                id="cancel-save"
                data-cy="entityCreateCancelButton"
                to="/mfg/eligibility-rule"
                replace
                variant="info"
              >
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

export default EligibilityRuleUpdate;
