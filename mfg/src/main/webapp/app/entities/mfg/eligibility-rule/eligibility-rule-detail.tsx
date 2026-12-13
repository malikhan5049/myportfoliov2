import React, { useEffect } from 'react';
import { Button, Col, Row } from 'react-bootstrap';
import { Translate } from 'react-jhipster';
import { Link, useParams } from 'react-router';

import { FontAwesomeIcon } from '@fortawesome/react-fontawesome';

import { useAppDispatch, useAppSelector } from 'app/config/store';

import { getEntity } from './eligibility-rule.reducer';

export const EligibilityRuleDetail = () => {
  const dispatch = useAppDispatch();

  const { id } = useParams<'id'>();

  useEffect(() => {
    dispatch(getEntity(id!));
  }, []);

  const eligibilityRuleEntity = useAppSelector(state => state.mfg.eligibilityRule.entity);
  return (
    <Row>
      <Col md="8">
        <h2 data-cy="eligibilityRuleDetailsHeading">
          <Translate contentKey="mfgApp.mfgEligibilityRule.detail.title">EligibilityRule</Translate>
        </h2>
        <dl className="jh-entity-details">
          <dt>
            <span id="id">
              <Translate contentKey="global.field.id">ID</Translate>
            </span>
          </dt>
          <dd>{eligibilityRuleEntity.id}</dd>
          <dt>
            <span id="kind">
              <Translate contentKey="mfgApp.mfgEligibilityRule.kind">Kind</Translate>
            </span>
          </dt>
          <dd>{eligibilityRuleEntity.kind}</dd>
          <dt>
            <span id="textEn">
              <Translate contentKey="mfgApp.mfgEligibilityRule.textEn">Text En</Translate>
            </span>
          </dt>
          <dd>{eligibilityRuleEntity.textEn}</dd>
          <dt>
            <span id="textAr">
              <Translate contentKey="mfgApp.mfgEligibilityRule.textAr">Text Ar</Translate>
            </span>
          </dt>
          <dd>{eligibilityRuleEntity.textAr}</dd>
          <dt>
            <Translate contentKey="mfgApp.mfgEligibilityRule.offer">Offer</Translate>
          </dt>
          <dd>{eligibilityRuleEntity.offer ? eligibilityRuleEntity.offer.id : ''}</dd>
          <dt>
            <Translate contentKey="mfgApp.mfgEligibilityRule.cardProduct">Card Product</Translate>
          </dt>
          <dd>{eligibilityRuleEntity.cardProduct ? eligibilityRuleEntity.cardProduct.id : ''}</dd>
          <dt>
            <Translate contentKey="mfgApp.mfgEligibilityRule.programme">Programme</Translate>
          </dt>
          <dd>{eligibilityRuleEntity.programme ? eligibilityRuleEntity.programme.id : ''}</dd>
        </dl>
        <Button as={Link as any} to="/mfg/eligibility-rule" replace variant="info" data-cy="entityDetailsBackButton">
          <FontAwesomeIcon icon="arrow-left" />{' '}
          <span className="d-none d-md-inline">
            <Translate contentKey="entity.action.back">Back</Translate>
          </span>
        </Button>
        &nbsp;
        <Button as={Link as any} to={`/mfg/eligibility-rule/${eligibilityRuleEntity.id}/edit`} replace variant="primary">
          <FontAwesomeIcon icon="pencil-alt" />{' '}
          <span className="d-none d-md-inline">
            <Translate contentKey="entity.action.edit">Edit</Translate>
          </span>
        </Button>
      </Col>
    </Row>
  );
};

export default EligibilityRuleDetail;
