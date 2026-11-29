import React, { useEffect, useState } from 'react';
import { Button, Table } from 'react-bootstrap';
import { JhiItemCount, JhiPagination, TextFormat, Translate, getPaginationState } from 'react-jhipster';
import { Link, useLocation, useNavigate } from 'react-router';

import { faSort, faSortDown, faSortUp } from '@fortawesome/free-solid-svg-icons';
import { FontAwesomeIcon } from '@fortawesome/react-fontawesome';

import { APP_DATE_FORMAT } from 'app/config/constants';
import { useAppDispatch, useAppSelector } from 'app/config/store';
import { overridePaginationStateWithQueryParams } from 'app/shared/util/entity-utils';
import { ASC, DESC, ITEMS_PER_PAGE, SORT } from 'app/shared/util/pagination.constants';

import { getEntities } from './app-card.reducer';

export const AppCard = () => {
  const dispatch = useAppDispatch();

  const pageLocation = useLocation();
  const navigate = useNavigate();

  const [paginationState, setPaginationState] = useState(
    overridePaginationStateWithQueryParams(getPaginationState(pageLocation, ITEMS_PER_PAGE, 'id'), pageLocation.search),
  );

  const appCardList = useAppSelector(state => state.gateway.appCard.entities);
  const loading = useAppSelector(state => state.gateway.appCard.loading);
  const totalItems = useAppSelector(state => state.gateway.appCard.totalItems);

  const getAllEntities = () => {
    dispatch(
      getEntities({
        page: paginationState.activePage - 1,
        size: paginationState.itemsPerPage,
        sort: `${paginationState.sort},${paginationState.order}`,
      }),
    );
  };

  const sortEntities = () => {
    getAllEntities();
    const endURL = `?page=${paginationState.activePage}&sort=${paginationState.sort},${paginationState.order}`;
    if (pageLocation.search !== endURL) {
      navigate(`${pageLocation.pathname}${endURL}`);
    }
  };

  useEffect(() => {
    sortEntities();
  }, [paginationState.activePage, paginationState.order, paginationState.sort]);

  useEffect(() => {
    const params = new URLSearchParams(pageLocation.search);
    const page = params.get('page');
    const sort = params.get(SORT);
    if (page && sort) {
      const sortSplit = sort.split(',');
      setPaginationState({
        ...paginationState,
        activePage: +page,
        sort: sortSplit[0],
        order: sortSplit[1],
      });
    }
  }, [pageLocation.search]);

  const sort = p => () => {
    setPaginationState({
      ...paginationState,
      order: paginationState.order === ASC ? DESC : ASC,
      sort: p,
    });
  };

  const handlePagination = currentPage =>
    setPaginationState({
      ...paginationState,
      activePage: currentPage,
    });

  const handleSyncList = () => {
    sortEntities();
  };

  const getSortIconByFieldName = (fieldName: string) => {
    const sortFieldName = paginationState.sort;
    const { order } = paginationState;
    if (sortFieldName !== fieldName) {
      return faSort;
    }
    return order === ASC ? faSortUp : faSortDown;
  };

  return (
    <div>
      <h2 id="app-card-heading" data-cy="AppCardHeading">
        <Translate contentKey="gatewayApp.appCard.home.title">App Cards</Translate>
        <div className="d-flex justify-content-end">
          <Button className="me-2" variant="info" onClick={handleSyncList} disabled={loading}>
            <FontAwesomeIcon icon="sync" spin={loading} />{' '}
            <Translate contentKey="gatewayApp.appCard.home.refreshListLabel">Refresh List</Translate>
          </Button>
          <Link to="/app-card/new" className="btn btn-primary jh-create-entity" id="jh-create-entity" data-cy="entityCreateButton">
            <FontAwesomeIcon icon="plus" />
            &nbsp;
            <Translate contentKey="gatewayApp.appCard.home.createLabel">Create new App Card</Translate>
          </Link>
        </div>
      </h2>
      <div className="table-responsive">
        {appCardList?.length > 0 ? (
          <Table responsive>
            <thead>
              <tr>
                <th className="hand" onClick={sort('id')}>
                  <Translate contentKey="gatewayApp.appCard.id">ID</Translate> <FontAwesomeIcon icon={getSortIconByFieldName('id')} />
                </th>
                <th className="hand" onClick={sort('title')}>
                  <Translate contentKey="gatewayApp.appCard.title">Title</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('title')} />
                </th>
                <th className="hand" onClick={sort('description')}>
                  <Translate contentKey="gatewayApp.appCard.description">Description</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('description')} />
                </th>
                <th className="hand" onClick={sort('classification')}>
                  <Translate contentKey="gatewayApp.appCard.classification">Classification</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('classification')} />
                </th>
                <th className="hand" onClick={sort('tags')}>
                  <Translate contentKey="gatewayApp.appCard.tags">Tags</Translate> <FontAwesomeIcon icon={getSortIconByFieldName('tags')} />
                </th>
                <th className="hand" onClick={sort('internal')}>
                  <Translate contentKey="gatewayApp.appCard.internal">Internal</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('internal')} />
                </th>
                <th className="hand" onClick={sort('serviceKey')}>
                  <Translate contentKey="gatewayApp.appCard.serviceKey">Service Key</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('serviceKey')} />
                </th>
                <th className="hand" onClick={sort('developerName')}>
                  <Translate contentKey="gatewayApp.appCard.developerName">Developer Name</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('developerName')} />
                </th>
                <th className="hand" onClick={sort('developerAvatarUrl')}>
                  <Translate contentKey="gatewayApp.appCard.developerAvatarUrl">Developer Avatar Url</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('developerAvatarUrl')} />
                </th>
                <th className="hand" onClick={sort('coverImageUrl')}>
                  <Translate contentKey="gatewayApp.appCard.coverImageUrl">Cover Image Url</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('coverImageUrl')} />
                </th>
                <th className="hand" onClick={sort('targetUrl')}>
                  <Translate contentKey="gatewayApp.appCard.targetUrl">Target Url</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('targetUrl')} />
                </th>
                <th className="hand" onClick={sort('repoUrl')}>
                  <Translate contentKey="gatewayApp.appCard.repoUrl">Repo Url</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('repoUrl')} />
                </th>
                <th className="hand" onClick={sort('appStoreUrl')}>
                  <Translate contentKey="gatewayApp.appCard.appStoreUrl">App Store Url</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('appStoreUrl')} />
                </th>
                <th className="hand" onClick={sort('menuLinks')}>
                  <Translate contentKey="gatewayApp.appCard.menuLinks">Menu Links</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('menuLinks')} />
                </th>
                <th className="hand" onClick={sort('addedDate')}>
                  <Translate contentKey="gatewayApp.appCard.addedDate">Added Date</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('addedDate')} />
                </th>
                <th className="hand" onClick={sort('setupMinutes')}>
                  <Translate contentKey="gatewayApp.appCard.setupMinutes">Setup Minutes</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('setupMinutes')} />
                </th>
                <th className="hand" onClick={sort('upvotes')}>
                  <Translate contentKey="gatewayApp.appCard.upvotes">Upvotes</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('upvotes')} />
                </th>
                <th className="hand" onClick={sort('downvotes')}>
                  <Translate contentKey="gatewayApp.appCard.downvotes">Downvotes</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('downvotes')} />
                </th>
                <th className="hand" onClick={sort('commentCount')}>
                  <Translate contentKey="gatewayApp.appCard.commentCount">Comment Count</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('commentCount')} />
                </th>
                <th className="hand" onClick={sort('impressions')}>
                  <Translate contentKey="gatewayApp.appCard.impressions">Impressions</Translate>{' '}
                  <FontAwesomeIcon icon={getSortIconByFieldName('impressions')} />
                </th>
                <th />
              </tr>
            </thead>
            <tbody>
              {appCardList.map(appCard => (
                <tr key={`entity-${appCard.id}`} data-cy="entityTable">
                  <td>
                    <Button as={Link as any} to={`/app-card/${appCard.id}`} variant="link" size="sm">
                      {appCard.id}
                    </Button>
                  </td>
                  <td>{appCard.title}</td>
                  <td>{appCard.description}</td>
                  <td>{appCard.classification}</td>
                  <td>{appCard.tags}</td>
                  <td>{appCard.internal ? 'true' : 'false'}</td>
                  <td>{appCard.serviceKey}</td>
                  <td>{appCard.developerName}</td>
                  <td>{appCard.developerAvatarUrl}</td>
                  <td>{appCard.coverImageUrl}</td>
                  <td>{appCard.targetUrl}</td>
                  <td>{appCard.repoUrl}</td>
                  <td>{appCard.appStoreUrl}</td>
                  <td>{appCard.menuLinks}</td>
                  <td>{appCard.addedDate ? <TextFormat type="date" value={appCard.addedDate} format={APP_DATE_FORMAT} /> : null}</td>
                  <td>{appCard.setupMinutes}</td>
                  <td>{appCard.upvotes}</td>
                  <td>{appCard.downvotes}</td>
                  <td>{appCard.commentCount}</td>
                  <td>{appCard.impressions}</td>
                  <td className="text-end">
                    <div className="btn-group flex-btn-group-container">
                      <Button as={Link as any} to={`/app-card/${appCard.id}`} variant="info" size="sm" data-cy="entityDetailsButton">
                        <FontAwesomeIcon icon="eye" />{' '}
                        <span className="d-none d-md-inline">
                          <Translate contentKey="entity.action.view">View</Translate>
                        </span>
                      </Button>
                      <Button
                        as={Link as any}
                        to={`/app-card/${appCard.id}/edit?page=${paginationState.activePage}&sort=${paginationState.sort},${paginationState.order}`}
                        variant="primary"
                        size="sm"
                        data-cy="entityEditButton"
                      >
                        <FontAwesomeIcon icon="pencil-alt" />{' '}
                        <span className="d-none d-md-inline">
                          <Translate contentKey="entity.action.edit">Edit</Translate>
                        </span>
                      </Button>
                      <Button
                        onClick={() =>
                          (globalThis.location.href = `/app-card/${appCard.id}/delete?page=${paginationState.activePage}&sort=${paginationState.sort},${paginationState.order}`)
                        }
                        variant="danger"
                        size="sm"
                        data-cy="entityDeleteButton"
                      >
                        <FontAwesomeIcon icon="trash" />{' '}
                        <span className="d-none d-md-inline">
                          <Translate contentKey="entity.action.delete">Delete</Translate>
                        </span>
                      </Button>
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </Table>
        ) : (
          !loading && (
            <div className="alert alert-warning">
              <Translate contentKey="gatewayApp.appCard.home.notFound">No App Cards found</Translate>
            </div>
          )
        )}
      </div>
      {totalItems ? (
        <div className={appCardList && appCardList.length > 0 ? '' : 'd-none'}>
          <div className="justify-content-center d-flex">
            <JhiItemCount page={paginationState.activePage} total={totalItems} itemsPerPage={paginationState.itemsPerPage} i18nEnabled />
          </div>
          <div className="justify-content-center d-flex">
            <JhiPagination
              activePage={paginationState.activePage}
              onSelect={handlePagination}
              maxButtons={5}
              itemsPerPage={paginationState.itemsPerPage}
              totalItems={totalItems}
            />
          </div>
        </div>
      ) : (
        ''
      )}
    </div>
  );
};

export default AppCard;
